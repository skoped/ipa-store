package mobile

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"sort"
	"strings"

	"github.com/majd/ipatool/v2/pkg/appstore"
)

type savedAccountMeta struct {
	Name  string `json:"name"`
	Email string `json:"email"`
}

func accountStoreDir(stateDir, email string) string {
	sum := sha256.Sum256([]byte(strings.ToLower(strings.TrimSpace(email))))
	return filepath.Join(stateDir, "accounts", hex.EncodeToString(sum[:12]))
}

func copyFile(source, destination string) error {
	input, err := os.Open(source)
	if err != nil {
		return err
	}
	defer input.Close()

	if err := os.MkdirAll(filepath.Dir(destination), 0o700); err != nil {
		return err
	}

	output, err := os.OpenFile(destination, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o600)
	if err != nil {
		return err
	}

	if _, err = io.Copy(output, input); err != nil {
		_ = output.Close()
		return err
	}

	return output.Close()
}

// saveCurrentAccount snapshots the active keychain item and cookies so the
// user can switch back to this Apple ID later.
func saveCurrentAccount(s *state, account appstore.Account) error {
	if strings.TrimSpace(account.Email) == "" {
		return nil
	}

	dir := accountStoreDir(s.stateDir, account.Email)
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return fmt.Errorf("create saved account folder: %w", err)
	}

	accountPath := filepath.Join(s.stateDir, "keychain", "account")
	if _, err := os.Stat(accountPath); err != nil {
		return fmt.Errorf("save account credentials: %w", err)
	}

	if err := copyFile(accountPath, filepath.Join(dir, "account")); err != nil {
		return fmt.Errorf("save account credentials: %w", err)
	}

	cookiesPath := filepath.Join(s.stateDir, "cookies.jar")
	if _, err := os.Stat(cookiesPath); err == nil {
		if err := copyFile(cookiesPath, filepath.Join(dir, "cookies.jar")); err != nil {
			return fmt.Errorf("save account cookies: %w", err)
		}
	}

	meta, err := json.Marshal(savedAccountMeta{Name: account.Name, Email: account.Email})
	if err != nil {
		return err
	}

	if err := os.WriteFile(filepath.Join(dir, "meta.json"), meta, 0o600); err != nil {
		return fmt.Errorf("save account details: %w", err)
	}

	return nil
}

func removeSavedAccount(stateDir, email string) error {
	if strings.TrimSpace(email) == "" {
		return nil
	}

	err := os.RemoveAll(accountStoreDir(stateDir, email))
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		return err
	}

	return nil
}

// resetActiveAccount removes the active account files and creates an empty
// client. Saved accounts in stateDir/accounts stay available for switching.
func resetActiveAccount(s *state) error {
	_ = os.Remove(filepath.Join(s.stateDir, "keychain", "account"))
	_ = os.Remove(filepath.Join(s.stateDir, "keychain", "kbsync-cache"))
	_ = os.Remove(filepath.Join(s.stateDir, "cookies.jar"))

	store, err := newStore(s.stateDir)
	if err != nil {
		return err
	}

	s.store = store

	return nil
}

// ListAccounts returns all saved Apple IDs as a JSON array. It returns "[]"
// when no Apple ID is saved.
func ListAccounts() (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	entries, err := os.ReadDir(filepath.Join(s.stateDir, "accounts"))
	if err != nil && !errors.Is(err, fs.ErrNotExist) {
		return "", fmt.Errorf("read saved accounts: %w", err)
	}

	accounts := make([]Account, 0, len(entries))
	activeEmail := ""
	if info, infoErr := s.store.AccountInfo(); infoErr == nil {
		activeEmail = strings.ToLower(info.Account.Email)
	}

	for _, entry := range entries {
		if !entry.IsDir() {
			continue
		}

		data, readErr := os.ReadFile(filepath.Join(s.stateDir, "accounts", entry.Name(), "meta.json"))
		if readErr != nil {
			continue
		}

		var meta savedAccountMeta
		if json.Unmarshal(data, &meta) != nil || strings.TrimSpace(meta.Email) == "" {
			continue
		}

		name := meta.Name
		sf := ""
		if info, infoErr := s.store.AccountInfo(); infoErr == nil && strings.EqualFold(info.Account.Email, meta.Email) {
			name = info.Account.Name
			sf = info.Account.StoreFront
		} else if raw, rawErr := os.ReadFile(filepath.Join(s.stateDir, "accounts", entry.Name(), "account")); rawErr == nil {
			var acc appstore.Account
			if json.Unmarshal(raw, &acc) == nil {
				if name == "" {
					name = acc.Name
				}
				sf = acc.StoreFront
			}
		}

		accounts = append(accounts, Account{Name: name, Email: meta.Email, StoreFront: sf})
	}

	sort.Slice(accounts, func(i, j int) bool {
		return strings.ToLower(accounts[i].Email) < strings.ToLower(accounts[j].Email)
	})

	_ = activeEmail

	return marshal(accounts)
}

// SwitchAccount makes a saved Apple ID active again and returns its JSON.
func SwitchAccount(email string) (string, error) {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return "", err
	}

	dir := accountStoreDir(s.stateDir, email)
	accountSource := filepath.Join(dir, "account")
	if _, err := os.Stat(accountSource); err != nil {
		return "", errors.New("this saved Apple ID was not found")
	}

	keychain := filepath.Join(s.stateDir, "keychain")
	if err := os.MkdirAll(keychain, 0o700); err != nil {
		return "", fmt.Errorf("open keychain folder: %w", err)
	}

	if err := copyFile(accountSource, filepath.Join(keychain, "account")); err != nil {
		return "", fmt.Errorf("restore saved Apple ID: %w", err)
	}

	_ = os.Remove(filepath.Join(keychain, "kbsync-cache"))

	cookiesSource := filepath.Join(dir, "cookies.jar")
	cookiesTarget := filepath.Join(s.stateDir, "cookies.jar")
	if _, err := os.Stat(cookiesSource); err == nil {
		if err := copyFile(cookiesSource, cookiesTarget); err != nil {
			return "", fmt.Errorf("restore saved cookies: %w", err)
		}
	} else {
		_ = os.Remove(cookiesTarget)
	}

	store, err := newStore(s.stateDir)
	if err != nil {
		return "", err
	}

	s.store = store

	info, err := store.AccountInfo()
	if err != nil {
		return "", fmt.Errorf("read switched account: %w", err)
	}

	return marshal(accountOf(info.Account))
}

// RemoveAccount removes a saved Apple ID. When it is active, it is also signed
// out on this phone.
func RemoveAccount(email string) error {
	opMu.Lock()
	defer opMu.Unlock()

	s, err := ready()
	if err != nil {
		return err
	}

	current := ""
	if info, infoErr := s.store.AccountInfo(); infoErr == nil {
		current = info.Account.Email
	}

	if strings.EqualFold(current, email) {
		_ = removeSavedAccount(s.stateDir, current)
		if err := s.store.Revoke(); err != nil && !errors.Is(err, fs.ErrNotExist) {
			return err
		}

		return resetActiveAccount(s)
	}

	return removeSavedAccount(s.stateDir, email)
}
