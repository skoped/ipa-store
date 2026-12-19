package mobile

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"
)

// Shelf is one row of recommended apps, such as "Top Free Games".
type Shelf struct {
	Title string    `json:"title"`
	Apps  []AppInfo `json:"apps"`
}

type rssLabel struct {
	Label string `json:"label"`
}

type rssEntry struct {
	Name   rssLabel   `json:"im:name"`
	Images []rssLabel `json:"im:image"`
	Price  struct {
		Attributes struct {
			Amount string `json:"amount"`
		} `json:"attributes"`
	} `json:"im:price"`
	Artist rssLabel `json:"im:artist"`
	ID     struct {
		Attributes struct {
			ID       string `json:"im:id"`
			BundleID string `json:"im:bundleId"`
		} `json:"attributes"`
	} `json:"id"`
	Category struct {
		Attributes struct {
			Label string `json:"label"`
		} `json:"attributes"`
	} `json:"category"`
}

type rssFeed struct {
	Feed struct {
		Entry json.RawMessage `json:"entry"`
	} `json:"feed"`
}

type feedSpec struct {
	title        string
	feed         string
	genre        string
	limit        int
	excludeGames bool
	max          int
}

var (
	browseSpecs = []feedSpec{
		{title: "Top Free Apps", feed: "topfreeapplications", limit: 25, excludeGames: true, max: 12},
		{title: "Top Free Games", feed: "topfreeapplications", genre: "6014", limit: 12, max: 12},
		{title: "Top Paid Apps", feed: "toppaidapplications", limit: 25, excludeGames: true, max: 12},
		{title: "Top Grossing Games", feed: "topgrossingapplications", genre: "6014", limit: 12, max: 12},
	}
	appsSpecs = []feedSpec{
		{title: "Top Free Apps", feed: "topfreeapplications", limit: 50, excludeGames: true, max: 20},
		{title: "Top Paid Apps", feed: "toppaidapplications", limit: 25, excludeGames: true, max: 20},
		{title: "Top Grossing Apps", feed: "topgrossingapplications", limit: 25, excludeGames: true, max: 20},
	}
	gamesSpecs = []feedSpec{
		{title: "Top Free Games", feed: "topfreeapplications", genre: "6014", limit: 25, max: 20},
		{title: "Top Paid Games", feed: "toppaidapplications", genre: "6014", limit: 25, max: 20},
		{title: "Top Grossing Games", feed: "topgrossingapplications", genre: "6014", limit: 25, max: 20},
	}
)

// Recommendations returns the Apple App Store charts for a page.
// page is "browse", "apps" or "games". The result is a JSON array of Shelf.
// It uses the signed-in account's App Store country when possible, and US
// otherwise.
func Recommendations(page string) (string, error) {
	specs := browseSpecs
	switch strings.ToLower(strings.TrimSpace(page)) {
	case "apps":
		specs = appsSpecs
	case "games":
		specs = gamesSpecs
	}

	country := "us"
	if s, err := ready(); err == nil {
		if info, err := s.store.AccountInfo(); err == nil {
			if code, err := s.store.CountryCode(info.Account.StoreFront); err == nil && len(code) == 2 {
				country = code
			}
		}
	}

	client := &http.Client{Timeout: 20 * time.Second}
	shelves := make([]Shelf, len(specs))
	errs := make([]error, len(specs))

	var wg sync.WaitGroup
	for index, spec := range specs {
		wg.Add(1)
		go func(index int, spec feedSpec) {
			defer wg.Done()
			apps, err := fetchShelf(client, country, spec)
			if err != nil {
				errs[index] = err
				return
			}
			shelves[index] = Shelf{Title: spec.title, Apps: apps}
		}(index, spec)
	}
	wg.Wait()

	out := make([]Shelf, 0, len(shelves))
	for index, shelf := range shelves {
		if errs[index] != nil || len(shelf.Apps) == 0 {
			continue
		}
		out = append(out, shelf)
	}

	if len(out) == 0 {
		for _, err := range errs {
			if err != nil {
				return "", fmt.Errorf("load App Store charts: %w", err)
			}
		}
		return "", errors.New("load App Store charts: no results")
	}

	return marshal(out)
}

func fetchShelf(client *http.Client, country string, spec feedSpec) ([]AppInfo, error) {
	url := fmt.Sprintf("https://itunes.apple.com/%s/rss/%s/limit=%d/json", country, spec.feed, spec.limit)
	if spec.genre != "" {
		url = fmt.Sprintf("https://itunes.apple.com/%s/rss/%s/limit=%d/genre=%s/json", country, spec.feed, spec.limit, spec.genre)
	}

	res, err := client.Get(url)
	if err != nil {
		return nil, err
	}
	defer res.Body.Close()

	if res.StatusCode != http.StatusOK {
		return nil, fmt.Errorf("%s: HTTP %d", spec.feed, res.StatusCode)
	}

	data, err := io.ReadAll(io.LimitReader(res.Body, 8<<20))
	if err != nil {
		return nil, err
	}

	apps, err := parseFeed(data)
	if err != nil {
		return nil, err
	}
	if spec.excludeGames {
		filtered := apps[:0]
		for _, app := range apps {
			if app.genre != "Games" {
				filtered = append(filtered, app)
			}
		}
		apps = filtered
	}

	if len(apps) > spec.max {
		apps = apps[:spec.max]
	}

	return apps, nil
}

// parseFeed reads an Apple iTunes RSS chart feed.
func parseFeed(data []byte) ([]AppInfo, error) {
	var feed rssFeed
	if err := json.Unmarshal(data, &feed); err != nil {
		return nil, err
	}

	raw := strings.TrimSpace(string(feed.Feed.Entry))
	if raw == "" || raw == "null" {
		return nil, nil
	}

	var entries []rssEntry
	if strings.HasPrefix(raw, "[") {
		if err := json.Unmarshal([]byte(raw), &entries); err != nil {
			return nil, err
		}
	} else {
		var entry rssEntry
		if err := json.Unmarshal([]byte(raw), &entry); err != nil {
			return nil, err
		}
		entries = []rssEntry{entry}
	}

	apps := make([]AppInfo, 0, len(entries))
	for _, entry := range entries {
		id, err := strconv.ParseInt(entry.ID.Attributes.ID, 10, 64)
		if err != nil || id == 0 {
			continue
		}

		price, _ := strconv.ParseFloat(entry.Price.Attributes.Amount, 64)
		artwork := ""
		if len(entry.Images) > 0 {
			artwork = strings.ReplaceAll(entry.Images[len(entry.Images)-1].Label, "100x100", "200x200")
		}

		apps = append(apps, AppInfo{
			ID:         id,
			BundleID:   entry.ID.Attributes.BundleID,
			Name:       entry.Name.Label,
			ArtistName: entry.Artist.Label,
			Price:      price,
			ArtworkURL: artwork,
			genre:      entry.Category.Attributes.Label,
		})
	}

	return apps, nil
}
