//go:build !android

package mobile

import (
	"encoding/json"
	"os"
	"testing"
)

func TestRecommendationsLive(t *testing.T) {
	if os.Getenv("IPATOOL_LIVE_CHARTS") == "" {
		t.Skip("set IPATOOL_LIVE_CHARTS=1 to test the real Apple charts")
	}

	for _, page := range []string{"browse", "apps", "games"} {
		raw, err := Recommendations(page)
		if err != nil {
			t.Fatalf("Recommendations(%q): %v", page, err)
		}
		var shelves []Shelf
		if err := json.Unmarshal([]byte(raw), &shelves); err != nil {
			t.Fatalf("Recommendations(%q) JSON: %v", page, err)
		}
		if len(shelves) == 0 {
			t.Fatalf("Recommendations(%q): no shelves", page)
		}
		for _, shelf := range shelves {
			if shelf.Title == "" || len(shelf.Apps) == 0 {
				t.Fatalf("Recommendations(%q): empty shelf %+v", page, shelf)
			}
			for _, app := range shelf.Apps {
				if app.ID == 0 || app.Name == "" || app.BundleID == "" || app.ArtworkURL == "" {
					t.Fatalf("Recommendations(%q): bad app %+v in %q", page, app, shelf.Title)
				}
			}
		}
		t.Logf("%s: %d shelves, first %q with %d apps (first: %s)", page, len(shelves), shelves[0].Title, len(shelves[0].Apps), shelves[0].Apps[0].Name)
	}
}
