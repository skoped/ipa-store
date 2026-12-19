//go:build !android

package mobile

import "testing"

func TestParseFeed(t *testing.T) {
	data := []byte(`{"feed":{"entry":[
		{"im:name":{"label":"Alpha"},"im:image":[{"label":"https://x/53x53bb.png"},{"label":"https://x/100x100bb.png"}],
		 "im:price":{"label":"Get","attributes":{"amount":"0.00"}},"im:artist":{"label":"Studio A"},
		 "id":{"label":"https://apps.apple.com/us/app/id1","attributes":{"im:id":"101","im:bundleId":"com.example.alpha"}},
		 "category":{"attributes":{"label":"Games"}}},
		{"im:name":{"label":"Beta"},"im:image":[{"label":"https://x/100x100bb.png"}],
		 "im:price":{"label":"$2.99","attributes":{"amount":"2.99"}},"im:artist":{"label":"Studio B"},
		 "id":{"label":"https://apps.apple.com/us/app/id2","attributes":{"im:id":"102","im:bundleId":"com.example.beta"}},
		 "category":{"attributes":{"label":"Utilities"}}}
	]}}`)

	apps, err := parseFeed(data)
	if err != nil {
		t.Fatalf("parseFeed: %v", err)
	}
	if len(apps) != 2 {
		t.Fatalf("len = %d, want 2", len(apps))
	}
	if apps[0].ID != 101 || apps[0].Name != "Alpha" || apps[0].BundleID != "com.example.alpha" ||
		apps[0].ArtistName != "Studio A" || apps[0].ArtworkURL != "https://x/200x200bb.png" {
		t.Fatalf("apps[0] = %+v", apps[0])
	}
	if apps[1].Price != 2.99 || apps[1].Genre != "Utilities" {
		t.Fatalf("apps[1] = %+v", apps[1])
	}

	single := []byte(`{"feed":{"entry":{"im:name":{"label":"One"},"im:image":[],"im:price":{"attributes":{"amount":"0"}},"im:artist":{"label":"S"},"id":{"attributes":{"im:id":"7","im:bundleId":"b"}},"category":{"attributes":{"label":"Games"}}}}}`)
	apps, err = parseFeed(single)
	if err != nil || len(apps) != 1 || apps[0].ID != 7 {
		t.Fatalf("single entry: apps=%+v err=%v", apps, err)
	}
}
