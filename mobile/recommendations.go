package mobile

import (
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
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
	browseExtras = []feedSpec{
		{title: "Top Free Utilities", feed: "topfreeapplications", genre: "6002", limit: 12, max: 12},
		{title: "Top Free Photo & Video", feed: "topfreeapplications", genre: "6015", limit: 12, max: 12},
	}
	appsExtras = []feedSpec{
		{title: "Top Free Productivity", feed: "topfreeapplications", genre: "6007", limit: 12, max: 12},
		{title: "Top Free Utilities", feed: "topfreeapplications", genre: "6002", limit: 12, max: 12},
	}
	gamesExtras = []feedSpec{
		{title: "Top Free Action Games", feed: "topfreeapplications", genre: "7001", limit: 12, max: 12},
		{title: "Top Free Puzzle Games", feed: "topfreeapplications", genre: "7012", limit: 12, max: 12},
	}
)

// Recommendations returns the Apple App Store charts for a page.
// page is "browse", "apps" or "games". The result is a JSON array of Shelf.
// It uses the signed-in account's App Store country when possible, and US
// otherwise.
func Recommendations(page string) (string, error) {
	return RecommendationsFor(page, "", "")
}

// RecommendationsFor returns App Store charts for a country, mixed with
// category rows and a "For you" row built from seeds. seedsJSON is a JSON array
// of recent search terms or app names. An empty country uses the account
// storefront. A personal row is omitted when no seed produces results.
func RecommendationsFor(page, country, seedsJSON string) (string, error) {
	page = strings.ToLower(strings.TrimSpace(page))
	specs := browseSpecs
	extras := browseExtras
	switch page {
	case "apps":
		specs = appsSpecs
		extras = appsExtras
	case "games":
		specs = gamesSpecs
		extras = gamesExtras
	}

	country = resolveCountry(country)

	client := &http.Client{Timeout: 20 * time.Second}
	allSpecs := make([]feedSpec, 0, len(specs)+len(extras))
	allSpecs = append(allSpecs, specs...)
	allSpecs = append(allSpecs, extras...)

	results := make([]Shelf, len(allSpecs))
	errs := make([]error, len(allSpecs))

	var wg sync.WaitGroup
	for index, spec := range allSpecs {
		wg.Add(1)
		go func(index int, spec feedSpec) {
			defer wg.Done()
			apps, err := fetchShelf(client, country, spec)
			if err != nil {
				errs[index] = err
				return
			}
			results[index] = Shelf{Title: spec.title, Apps: apps}
		}(index, spec)
	}

	var personal Shelf
	seeds := parseSeeds(seedsJSON)
	if len(seeds) > 0 {
		wg.Add(1)
		go func() {
			defer wg.Done()
			apps := fetchPersonal(client, country, seeds)
			if len(apps) > 0 {
				personal = Shelf{Title: "For you", Apps: apps}
			}
		}()
	}

	wg.Wait()

	base := make([]Shelf, 0, len(specs))
	for index := 0; index < len(specs); index++ {
		if errs[index] == nil && len(results[index].Apps) > 0 {
			base = append(base, results[index])
		}
	}

	if len(base) == 0 {
		for index := 0; index < len(specs); index++ {
			if errs[index] != nil {
				return "", fmt.Errorf("load App Store charts: %w", errs[index])
			}
		}
		return "", errors.New("load App Store charts: no results")
	}

	extra := make([]Shelf, 0, len(extras))
	for index := len(specs); index < len(allSpecs); index++ {
		if errs[index] == nil && len(results[index].Apps) > 0 {
			extra = append(extra, results[index])
		}
	}

	out := make([]Shelf, 0, 1+len(base)+len(extra))
	if len(personal.Apps) > 0 {
		out = append(out, personal)
	}

	// Put a category row after each chart row so pages have variety while the
	// real App Store charts stay at the top of each section.
	for index, shelf := range base {
		out = append(out, shelf)
		if index < len(extra) {
			out = append(out, extra[index])
		}
	}

	return marshal(out)
}

func resolveCountry(country string) string {
	country = strings.ToLower(strings.TrimSpace(country))
	if len(country) == 2 && country[0] >= 'a' && country[0] <= 'z' && country[1] >= 'a' && country[1] <= 'z' {
		return country
	}

	if s, err := ready(); err == nil {
		if info, err := s.store.AccountInfo(); err == nil {
			if code, err := s.store.CountryCode(info.Account.StoreFront); err == nil && len(code) == 2 {
				return strings.ToLower(code)
			}
		}
	}

	return "us"
}

func parseSeeds(raw string) []string {
	raw = strings.TrimSpace(raw)
	if raw == "" {
		return nil
	}

	var values []string
	if err := json.Unmarshal([]byte(raw), &values); err != nil {
		return nil
	}

	seen := make(map[string]bool)
	seeds := make([]string, 0, 4)
	for _, value := range values {
		value = strings.TrimSpace(value)
		key := strings.ToLower(value)
		if len(value) < 2 || seen[key] {
			continue
		}
		seen[key] = true
		seeds = append(seeds, value)
		if len(seeds) == 4 {
			break
		}
	}

	return seeds
}

type itunesSearchResponse struct {
	Results []struct {
		TrackID       int64   `json:"trackId"`
		BundleID      string  `json:"bundleId"`
		TrackName     string  `json:"trackName"`
		ArtistName    string  `json:"artistName"`
		Version       string  `json:"version"`
		Price         float64 `json:"price"`
		ArtworkURL100 string  `json:"artworkUrl100"`
		PrimaryGenre  string  `json:"primaryGenreName"`
	} `json:"results"`
}

// fetchPersonal searches the public App Store catalog for apps related to the
// user's recent searches and apps. It returns apps in a stable order.
func fetchPersonal(client *http.Client, country string, seeds []string) []AppInfo {
	type result struct {
		index int
		apps  []AppInfo
	}

	channel := make(chan result, len(seeds))

	for index, seed := range seeds {
		go func(index int, seed string) {
			endpoint := fmt.Sprintf("https://itunes.apple.com/search?term=%s&entity=software&limit=6&country=%s", url.QueryEscape(seed), country)
			response, err := client.Get(endpoint)
			if err != nil {
				channel <- result{index: index}
				return
			}
			defer response.Body.Close()
			if response.StatusCode != http.StatusOK {
				channel <- result{index: index}
				return
			}

			data, err := io.ReadAll(io.LimitReader(response.Body, 4<<20))
			if err != nil {
				channel <- result{index: index}
				return
			}

			var decoded itunesSearchResponse
			if json.Unmarshal(data, &decoded) != nil {
				channel <- result{index: index}
				return
			}

			apps := make([]AppInfo, 0, len(decoded.Results))
			for _, item := range decoded.Results {
				if item.TrackID == 0 || item.TrackName == "" {
					continue
				}
				apps = append(apps, AppInfo{
					ID:         item.TrackID,
					BundleID:   item.BundleID,
					Name:       item.TrackName,
					ArtistName: item.ArtistName,
					Version:    item.Version,
					Price:      item.Price,
					ArtworkURL: strings.ReplaceAll(item.ArtworkURL100, "100x100", "200x200"),
					Genre:      item.PrimaryGenre,
				})
			}

			channel <- result{index: index, apps: apps}
		}(index, seed)
	}

	ordered := make([][]AppInfo, len(seeds))
	for range seeds {
		item := <-channel
		ordered[item.index] = item.apps
	}

	seen := make(map[int64]bool)
	out := make([]AppInfo, 0, 20)
	for _, apps := range ordered {
		for _, app := range apps {
			if seen[app.ID] {
				continue
			}
			seen[app.ID] = true
			out = append(out, app)
			if len(out) == 12 {
				return out
			}
		}
	}

	return out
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
			if app.Genre != "Games" {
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
			Genre:      entry.Category.Attributes.Label,
		})
	}

	return apps, nil
}
