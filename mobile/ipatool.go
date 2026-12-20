// Package mobile exposes the ipatool App Store core to Android through gomobile.
package mobile

import (
	"context"
	"crypto/rand"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"

	cookiejar "github.com/juju/persistent-cookiejar"
	"github.com/majd/ipatool/v2/pkg/appstore"
	"github.com/schollz/progressbar/v3"

	"github.com/majd/ipatool/v2/pkg/util/machine"
	"github.com/majd/ipatool/v2/pkg/util/operatingsystem"
)

// Progress receives download progress updates.
type Progress interface {
	// OnProgress reports downloaded bytes and the total size in bytes.
	// The total is -1 when the server does not report a size.
	OnProgress(done int64, total int64)
}

type state struct {
	store    appstore.AppStore
	stateDir string
}

var (
	mu             sync.Mutex
	opMu           sync.Mutex
	downloadMu     sync.Mutex
	cancelDownload context.CancelFunc
	app            *state
	setup          error
)

// fileKeychain keeps ipatool credentials as files in the app's private state directory.
type fileKeychain struct {
	dir string
}

func (k *fileKeychain) path(key string) string {
	return filepath.Join(k.dir, "keychain", strings.ReplaceAll(key, "/", "_"))
}

func (k *fileKeychain) Get(key string) ([]byte, error) {
	data, err := os.ReadFile(k.path(key))
	if err != nil {
		return nil, fmt.Errorf("read keychain item %q: %w", key, err)
	}

	return data, nil
}

func (k *fileKeychain) Set(key string, data []byte) error {
	path := k.path(key)
	if err := os.MkdirAll(filepath.Dir(path), 0o700); err != nil {
		return fmt.Errorf("create keychain directory: %w", err)
	}

	if err := os.WriteFile(path, data, 0o600); err != nil {
		return fmt.Errorf("write keychain item %q: %w", key, err)
	}

	return nil
}

func (k *fileKeychain) Remove(key string) error {
	if err := os.Remove(k.path(key)); err != nil {
		return fmt.Errorf("remove keychain item %q: %w", key, err)
	}

	return nil
}

// androidMachine uses the device network address when Android exposes it.
// Otherwise it uses a random address that stays the same for this install.
type androidMachine struct {
	machine.Machine
	fallback func() (string, error)
}

func (m androidMachine) MacAddress() (string, error) {
	address, err := m.Machine.MacAddress()
	if err == nil {
		return address, nil
	}

	return m.fallback()
}

func stableMacAddress(stateDir string) (string, error) {
	path := filepath.Join(stateDir, "machine-mac")

	if data, err := os.ReadFile(path); err == nil {
		address := strings.TrimSpace(string(data))
		if address != "" {
			return address, nil
		}
	}

	value := make([]byte, 6)
	if _, err := rand.Read(value); err != nil {
		return "", fmt.Errorf("generate machine address: %w", err)
	}

	// Clear the multicast bit and set the locally administered bit.
	value[0] = (value[0] | 0x02) &^ 0x01

	address := fmt.Sprintf("%02x:%02x:%02x:%02x:%02x:%02x", value[0], value[1], value[2], value[3], value[4], value[5])
	if err := os.WriteFile(path, []byte(address), 0o600); err != nil {
		return "", fmt.Errorf("save machine address: %w", err)
	}

	return address, nil
}

// Init prepares storage for the ipatool core. Call it once before other functions.
// stateDir holds credentials and cookies; cacheDir holds downloaded Apple assets;
// nativeLibDir is the app's native library directory that contains libunicorn.so.
func Init(stateDir, cacheDir, nativeLibDir string) error {
	mu.Lock()
	defer mu.Unlock()

	if app != nil {
		return nil
	}

	if err := os.MkdirAll(stateDir, 0o700); err != nil {
		setup = fmt.Errorf("create state directory: %w", err)
		return setup
	}

	if err := os.MkdirAll(cacheDir, 0o700); err != nil {
		setup = fmt.Errorf("create cache directory: %w", err)
		return setup
	}

	// Android is not writable at Go's default temp directory
	// (/data/local/tmp), so temporary workspaces go in the app cache.
	tempDir := filepath.Join(cacheDir, "tmp")
	if err := os.MkdirAll(tempDir, 0o700); err != nil {
		setup = fmt.Errorf("create temp directory: %w", err)
		return setup
	}

	os.Setenv("TMPDIR", tempDir)

	// Fall back to DNS-over-HTTPS when the phone's DNS blocks a name.
	_ = installDNSFallback()

	os.Setenv("XDG_STATE_HOME", stateDir)
	os.Setenv("XDG_CACHE_HOME", cacheDir)
	os.Setenv("HOME", stateDir)

	if nativeLibDir != "" {
		os.Setenv("IPATOOL_UNICORN_LIBRARY", filepath.Join(nativeLibDir, "libunicorn.so"))
	}

	store, err := newStore(stateDir)
	if err != nil {
		setup = err
		return setup
	}

	app = &state{store: store, stateDir: stateDir}

	return nil
}

// newStore creates the ipatool client for a state directory. Android creates
// one client per active account so switching accounts loads that account's
// saved keychain item and cookies.
func newStore(stateDir string) (appstore.AppStore, error) {
	jar, err := cookiejar.New(&cookiejar.Options{Filename: filepath.Join(stateDir, "cookies.jar")})
	if err != nil {
		return nil, fmt.Errorf("open cookie jar: %w", err)
	}

	osLayer := operatingsystem.New()
	baseMachine := machine.New(machine.Args{OS: osLayer})
	device := androidMachine{
		Machine: baseMachine,
		fallback: func() (string, error) {
			return stableMacAddress(stateDir)
		},
	}

	return appstore.NewAppStore(appstore.Args{
		CookieJar:       jar,
		OperatingSystem: osLayer,
		Machine:         device,
		Keychain:        &fileKeychain{dir: stateDir},
	}), nil
}

func ready() (*state, error) {
	mu.Lock()
	defer mu.Unlock()

	if app != nil {
		return app, nil
	}

	if setup != nil {
		return nil, setup
	}

	return nil, errors.New("ipatool core is not initialized")
}

type Account struct {
	Name       string `json:"name"`
	Email      string `json:"email"`
	StoreFront string `json:"storeFront"`
}

type LoginResult struct {
	Status  string   `json:"status"`
	Account *Account `json:"account,omitempty"`
}

type AppInfo struct {
	ID         int64   `json:"id"`
	BundleID   string  `json:"bundleId"`
	Name       string  `json:"name"`
	ArtistName string  `json:"artistName"`
	Version    string  `json:"version"`
	Price      float64 `json:"price"`
	ArtworkURL string  `json:"artworkUrl"`
	Genre      string  `json:"genre,omitempty"`
}

// AccountInfo returns the signed-in account as JSON, or an empty string when
// no account is saved.
func AccountInfo() (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	out, err := s.store.AccountInfo()
	if err != nil {
		if errors.Is(err, fs.ErrNotExist) {
			return "", nil
		}

		return "", err
	}

	return marshal(accountOf(out.Account))
}

func accountOf(account appstore.Account) *Account {
	return &Account{Name: account.Name, Email: account.Email, StoreFront: account.StoreFront}
}

// Login signs in to the App Store and returns JSON with a status of "ok" or
// "2fa_required". When the status is "2fa_required", call Login again with the
// 2FA code.
func Login(email, password, authCode string) (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	if strings.TrimSpace(email) == "" || password == "" {
		return "", errors.New("Apple ID and password are required")
	}

	out, err := s.store.Login(appstore.LoginInput{Email: email, Password: password, AuthCode: authCode})
	if err != nil {
		if errors.Is(err, appstore.ErrAuthCodeRequired) {
			return marshal(LoginResult{Status: "2fa_required"})
		}

		return "", err
	}

	if err := saveCurrentAccount(s, out.Account); err != nil {
		return "", err
	}

	return marshal(LoginResult{Status: "ok", Account: accountOf(out.Account)})
}

// Logout removes the saved App Store credentials and session cookies.
func Logout() error {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return err
	}

	if info, infoErr := s.store.AccountInfo(); infoErr == nil {
		_ = removeSavedAccount(s.stateDir, info.Account.Email)
	}

	if err := s.store.Revoke(); err != nil && !errors.Is(err, fs.ErrNotExist) {
		return err
	}

	return resetActiveAccount(s)
}

// Search finds iOS apps on the App Store. It returns a JSON array of AppInfo.
func Search(term string, limit int) (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	term = strings.TrimSpace(term)
	if term == "" {
		return "[]", nil
	}

	if limit <= 0 {
		limit = 10
	}

	info, err := s.store.AccountInfo()
	if err != nil {
		if errors.Is(err, fs.ErrNotExist) {
			return "", errors.New("sign in first")
		}

		return "", err
	}

	out, err := s.store.Search(appstore.SearchInput{
		Account:  info.Account,
		Term:     term,
		Limit:    int64(limit),
		Platform: appstore.PlatformIPhone,
	})
	if err != nil {
		return "", err
	}

	apps := make([]AppInfo, 0, len(out.Results))
	for _, item := range out.Results {
		apps = append(apps, AppInfo{
			ID:         item.ID,
			BundleID:   item.BundleID,
			Name:       item.Name,
			ArtistName: item.ArtistName,
			Version:    item.Version,
			Price:      item.Price,
			// Ask the Apple CDN for a 200x200 icon instead of the 100x100 one.
			ArtworkURL: strings.ReplaceAll(item.ArtworkURL, "100x100", "200x200"),
		})
	}

	return marshal(apps)
}

// Download downloads the iOS app package into outputDir. When the account does
// not own the app and acquireLicense is true, it obtains a free license first.
// It returns the path of the saved .ipa file.
func Download(appID int64, bundleID, outputDir string, acquireLicense bool, progress Progress) (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	if appID == 0 && bundleID == "" {
		return "", errors.New("app ID or bundle ID is required")
	}

	if outputDir == "" {
		outputDir = filepath.Join(s.stateDir, "downloads")
	}

	if err := os.MkdirAll(outputDir, 0o700); err != nil {
		return "", fmt.Errorf("create download directory: %w", err)
	}

	info, err := s.store.AccountInfo()
	if err != nil {
		if errors.Is(err, fs.ErrNotExist) {
			return "", errors.New("sign in first")
		}

		return "", err
	}

	acc := info.Account
	target := appstore.App{ID: appID, BundleID: bundleID}
	platform := appstore.PlatformIPhone

	if bundleID != "" {
		lookup, lookupErr := s.store.Lookup(appstore.LookupInput{Account: acc, AppID: appID, BundleID: bundleID, Platform: platform})
		if lookupErr == nil {
			target = lookup.App
		} else if appID == 0 || !errors.Is(lookupErr, appstore.ErrAppNotFound) {
			return "", lookupErr
		}
	}

	bar := progressbar.NewOptions64(1,
		progressbar.OptionSetWriter(io.Discard),
		progressbar.OptionSetVisibility(false),
		progressbar.OptionThrottle(0),
		progressbar.OptionSetRenderBlankState(false),
	)

	stopProgress := reportProgress(bar, progress)
	defer stopProgress()

	ctx, cancel := context.WithCancel(context.Background())
	downloadMu.Lock()
	cancelDownload = cancel
	downloadMu.Unlock()
	defer func() {
		cancel()
		downloadMu.Lock()
		cancelDownload = nil
		downloadMu.Unlock()
	}()

	download := func(account appstore.Account) (appstore.DownloadOutput, error) {
		if ctx.Err() != nil {
			return appstore.DownloadOutput{}, errors.New("download canceled")
		}

		return s.store.Download(appstore.DownloadInput{
			Context:    ctx,
			Account:    account,
			App:        target,
			OutputPath: outputDir,
			Progress:   bar,
			Platform:   platform,
			ApplySinfs: true,
		})
	}

	out, err := download(acc)
	if err != nil && errors.Is(err, appstore.ErrPasswordTokenExpired) && acc.Password != "" {
		login, loginErr := s.store.Login(appstore.LoginInput{Email: acc.Email, Password: acc.Password})
		if loginErr != nil {
			return "", loginErr
		}

		acc = login.Account
		out, err = download(acc)
	}

	if err != nil && errors.Is(err, appstore.ErrLicenseRequired) {
		if !acquireLicense {
			return "", errors.New("this Apple ID does not own this app; allow license acquisition and try again")
		}

		if purchaseErr := s.store.Purchase(appstore.PurchaseInput{Account: acc, App: target, Platform: platform}); purchaseErr != nil && !errors.Is(purchaseErr, appstore.ErrLicenseAlreadyExists) {
			return "", fmt.Errorf("acquire license: %w", purchaseErr)
		}

		refreshed, infoErr := s.store.AccountInfo()
		if infoErr != nil {
			return "", infoErr
		}

		acc = refreshed.Account
		out, err = download(acc)
	}

	if err != nil {
		if ctx.Err() != nil {
			return "", errors.New("download canceled")
		}

		return "", err
	}

	if !out.SinfsApplied {
		if err := s.store.ReplicateSinf(appstore.ReplicateSinfInput{Sinfs: out.Sinfs, PackagePath: out.DestinationPath}); err != nil {
			return "", fmt.Errorf("apply package metadata: %w", err)
		}
	}

	if progress != nil {
		size := int64(0)
		if info, statErr := os.Stat(out.DestinationPath); statErr == nil {
			size = info.Size()
		}

		progress.OnProgress(size, size)
	}

	return out.DestinationPath, nil
}

// reportProgress polls the download bar and forwards values to the listener.
func reportProgress(bar *progressbar.ProgressBar, progress Progress) func() {
	if progress == nil {
		return func() {}
	}

	done := make(chan struct{})
	stopped := make(chan struct{})

	go func() {
		defer close(stopped)

		ticker := time.NewTicker(400 * time.Millisecond)
		defer ticker.Stop()

		for {
			select {
			case <-done:
				return
			case <-ticker.C:
				st := bar.State()
				progress.OnProgress(int64(st.CurrentBytes), st.Max)
			}
		}
	}()

	return func() {
		close(done)
		<-stopped
	}
}

func marshal(value any) (string, error) {
	data, err := json.Marshal(value)
	if err != nil {
		return "", err
	}

	return string(data), nil
}

// CancelDownload stops the active download. The download returns the error
// "download canceled".
func CancelDownload() {
	downloadMu.Lock()
	cancel := cancelDownload
	downloadMu.Unlock()

	if cancel != nil {
		cancel()
	}
}

// GetLicense acquires a free App Store license for the app. It returns nil when
// the account already owns the app.
func GetLicense(appID int64, bundleID string) error {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return err
	}

	if appID == 0 && bundleID == "" {
		return errors.New("app ID or bundle ID is required")
	}

	info, err := s.store.AccountInfo()
	if err != nil {
		if errors.Is(err, fs.ErrNotExist) {
			return errors.New("sign in first")
		}

		return err
	}

	acc := info.Account
	target := appstore.App{ID: appID, BundleID: bundleID}
	if bundleID != "" || appID != 0 {
		lookup, lookupErr := s.store.Lookup(appstore.LookupInput{Account: acc, AppID: appID, BundleID: bundleID, Platform: appstore.PlatformIPhone})
		if lookupErr == nil {
			target = lookup.App
		} else if bundleID != "" && appID != 0 && !errors.Is(lookupErr, appstore.ErrAppNotFound) {
			return lookupErr
		}
	}

	if target.ID == 0 {
		return errors.New("app was not found on the App Store")
	}

	purchase := func(account appstore.Account) error {
		err := s.store.Purchase(appstore.PurchaseInput{Account: account, App: target, Platform: appstore.PlatformIPhone})
		if errors.Is(err, appstore.ErrLicenseAlreadyExists) {
			return nil
		}

		return err
	}

	err = purchase(acc)
	if errors.Is(err, appstore.ErrPasswordTokenExpired) {
		if acc.Password == "" {
			return errors.New("Apple ID session expired. Sign out and sign in again.")
		}

		login, loginErr := s.store.Login(appstore.LoginInput{Email: acc.Email, Password: acc.Password})
		if loginErr != nil {
			return loginErr
		}

		acc = login.Account
		err = purchase(acc)
	}

	return err
}

// CountryCode returns the lowercase App Store country code for the signed-in
// account, or "us" when no account is signed in.
func CountryCode() (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "us", err
	}

	info, err := s.store.AccountInfo()
	if err != nil {
		if errors.Is(err, fs.ErrNotExist) {
			return "us", nil
		}

		return "us", err
	}

	code, err := s.store.CountryCode(info.Account.StoreFront)
	if err != nil || len(code) != 2 {
		return "us", nil
	}

	return code, nil
}
