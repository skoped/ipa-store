package mobile

import (
	"context"
	"fmt"
	"io"
	"net/http"
	"time"
)

type HostCheck struct {
	Host   string `json:"host"`
	OK     bool   `json:"ok"`
	Millis int64  `json:"millis"`
	Error  string `json:"error,omitempty"`
}

// CheckAppleHosts checks the App Store, purchase and CDN hosts right now.
// It uses the same resolver and transport as the real Apple calls.
func CheckAppleHosts() (string, error) {
	hosts := []string{
		"itunes.apple.com",
		"p33-buy.itunes.apple.com",
		"iosapps.itunes.apple.com",
	}

	client := &http.Client{
		Transport: http.DefaultTransport,
		Timeout:   12 * time.Second,
	}

	results := make([]HostCheck, 0, len(hosts))
	for _, host := range hosts {
		start := time.Now()
		ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
		request, err := http.NewRequestWithContext(ctx, http.MethodHead, "https://"+host+"/", nil)
		if err != nil {
			cancel()
			results = append(results, HostCheck{Host: host, Error: err.Error()})
			continue
		}
		request.Header.Set("User-Agent", "IPA-Store-Android")
		response, err := client.Do(request)
		elapsed := time.Since(start).Milliseconds()
		if err != nil {
			cancel()
			results = append(results, HostCheck{Host: host, Millis: elapsed, Error: err.Error()})
			continue
		}
		_, _ = io.Copy(io.Discard, io.LimitReader(response.Body, 1024))
		_ = response.Body.Close()
		cancel()
		check := HostCheck{Host: host, OK: true, Millis: elapsed}
		if response.StatusCode >= 400 {
			check.OK = false
			check.Error = fmt.Sprintf("HTTP %d", response.StatusCode)
		}
		results = append(results, check)
	}

	return marshal(results)
}
