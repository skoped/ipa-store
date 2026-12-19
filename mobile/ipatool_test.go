//go:build !android

package mobile

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestCoreWithoutAccount(t *testing.T) {
	dir := t.TempDir()
	before := os.TempDir()
	if err := Init(dir+"/state", dir+"/cache", ""); err != nil {
		t.Fatalf("Init: %v", err)
	}
	t.Cleanup(func() { _ = os.Setenv("TMPDIR", before) })

	if got, want := os.TempDir(), filepath.Join(dir, "cache", "tmp"); got != want {
		t.Fatalf("TempDir = %q, want %q", got, want)
	}
	workspace, err := os.MkdirTemp("", "workspace-test-*")
	if err != nil {
		t.Fatalf("MkdirTemp: %v", err)
	}
	_ = os.RemoveAll(workspace)
	_ = os.Setenv("TMPDIR", before)

	info, err := AccountInfo()
	if err != nil {
		t.Fatalf("AccountInfo: %v", err)
	}
	if info != "" {
		t.Fatalf("AccountInfo = %q, want empty", info)
	}

	if _, err := Search("xcode", 1); err == nil || !strings.Contains(err.Error(), "sign in first") {
		t.Fatalf("Search error = %v, want sign in first", err)
	}

	if _, err := Download(1, "", dir, false, nil); err == nil || !strings.Contains(err.Error(), "sign in first") {
		t.Fatalf("Download error = %v, want sign in first", err)
	}

	if _, err := Login("", "", ""); err == nil {
		t.Fatal("Login with empty email: want error")
	}

	if _, err := AccountInfo(); err != nil {
		t.Fatalf("AccountInfo after failed calls: %v", err)
	}
}

func TestInitIsIdempotent(t *testing.T) {
	dir := t.TempDir()
	if err := Init(dir+"/state", dir+"/cache", ""); err != nil {
		t.Fatalf("first Init: %v", err)
	}
	if err := Init(dir+"/other", dir+"/other", ""); err != nil {
		t.Fatalf("second Init: %v", err)
	}
}
