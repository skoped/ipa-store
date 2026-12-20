package mobile

import (
	"bytes"
	"log"
	"context"
	"encoding/binary"
	"errors"
	"fmt"
	"io"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

// Some mobile networks answer DNS slowly or block Apple host names. This file
// races the phone resolver and DNS-over-HTTPS, caches good answers, and dials
// every returned address in parallel so one slow address cannot stall a request.

const (
	dnsTypeA    = 1
	dnsTypeAAAA = 28

	dnsRcodeSuccess  = 0
	dnsRcodeServFail = 2

	dnsCacheTTL     = 60 * time.Second
	dnsLookupBudget = 2 * time.Second
	dialBudget      = 8 * time.Second
)

var (
	systemResolver = net.DefaultResolver

	lookupSystem = func(ctx context.Context, host string) ([]net.IP, error) {
		return systemResolver.LookupIP(ctx, "ip", host)
	}

	dohEndpoints = []string{
		"https://1.1.1.1/dns-query",
		"https://8.8.8.8/dns-query",
		"https://[2606:4700:4700::1111]/dns-query",
		"https://[2001:4860:4860::8888]/dns-query",
	}

	dohHTTP = &http.Client{
		Timeout: 2 * time.Second,
		Transport: &http.Transport{
			ForceAttemptHTTP2: true,
			MaxIdleConns:      4,
			IdleConnTimeout:   60 * time.Second,
			TLSHandshakeTimeout: 2 * time.Second,
		},
	}

	dnsOnce       sync.Once
	dnsInstallErr error
	dnsServerAddr string

	dnsCacheMu sync.Mutex
	dnsCache   = map[string]dnsCacheEntry{}
	preferred  = map[string]net.IP{}
)

type dnsCacheEntry struct {
	ips    []net.IP
	expiry time.Time
}

func installDNSFallback() error {
	dnsOnce.Do(func() {
		conn, err := net.ListenPacket("udp", "127.0.0.1:0")
		if err != nil {
			dnsInstallErr = fmt.Errorf("start local DNS server: %w", err)
			return
		}

		go serveDNS(conn)
		dnsServerAddr = conn.LocalAddr().String()
	})

	if dnsInstallErr != nil || dnsServerAddr == "" {
		return dnsInstallErr
	}

	net.DefaultResolver = &net.Resolver{
		PreferGo: true,
		Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
			if network != "udp" {
				return nil, fmt.Errorf("local DNS server does not use %s", network)
			}
			var dialer net.Dialer
			return dialer.DialContext(ctx, "udp", dnsServerAddr)
		},
	}

	return nil
}

// installAppleTransport installs one keep-alive transport with our resolver.
// ipatool clones http.DefaultTransport for its App Store clients, so all Apple
// calls use the same cached resolver and timeouts.
func installAppleTransport() {
	base, ok := http.DefaultTransport.(*http.Transport)
	if !ok {
		base = &http.Transport{}
	}
	transport := base.Clone()
	transport.DialContext = dialAppleContext
	transport.TLSHandshakeTimeout = 8 * time.Second
	transport.ResponseHeaderTimeout = 12 * time.Second
	transport.IdleConnTimeout = 90 * time.Second
	transport.MaxIdleConns = 24
	transport.MaxIdleConnsPerHost = 8
	transport.ExpectContinueTimeout = time.Second
	transport.ForceAttemptHTTP2 = true

	http.DefaultTransport = transport
	http.DefaultClient.Transport = transport
}

func serveDNS(conn net.PacketConn) {
	buf := make([]byte, 2048)
	for {
		n, addr, err := conn.ReadFrom(buf)
		if err != nil {
			return
		}
		query := bytes.Clone(buf[:n])
		go func() {
			if response := answerDNSQuery(query); response != nil {
				_, _ = conn.WriteTo(response, addr)
			}
		}()
	}
}

func answerDNSQuery(query []byte) []byte {
	name, qtype, _, end, ok := parseDNSQuestion(query)
	if !ok {
		return nil
	}

	if (qtype == dnsTypeA || qtype == dnsTypeAAAA) && name != "" {
		ctx, cancel := context.WithTimeout(context.Background(), dnsLookupBudget)
		defer cancel()
		ips, err := lookupIPs(ctx, name)
		if err == nil && len(ips) > 0 {
			return systemResponse(query, end, qtype, ips)
		}
	}

	ctx, cancel := context.WithTimeout(context.Background(), dnsLookupBudget)
	defer cancel()
	if response, err := dohRelay(ctx, query); err == nil {
		return response
	}

	if name == "" {
		return nil
	}
	return buildDNSResponse(query, end, dnsRcodeServFail, nil)
}

func lookupIPs(ctx context.Context, host string) ([]net.IP, error) {
	host = strings.TrimSuffix(strings.ToLower(strings.TrimSpace(host)), ".")

	dnsCacheMu.Lock()
	if entry, ok := dnsCache[host]; ok && time.Now().Before(entry.expiry) {
		ips := append([]net.IP(nil), entry.ips...)
		ip := preferred[host]
		dnsCacheMu.Unlock()
		if ip != nil {
			ips = putFirst(ips, ip)
		}
		return ips, nil
	}
	dnsCacheMu.Unlock()

	ctx, cancel := context.WithTimeout(ctx, dnsLookupBudget)
	defer cancel()

	type result struct {
		ips []net.IP
		err error
	}
	results := make(chan result, 2)

	go func() {
		ips, err := lookupSystem(ctx, host)
		results <- result{ips: ips, err: err}
	}()

	go func() {
		ips, err := lookupDoH(ctx, host)
		results <- result{ips: ips, err: err}
	}()

	var all []net.IP
	var firstErr error
	timer := time.NewTimer(dnsLookupBudget)
	defer timer.Stop()
	grace := time.NewTimer(200 * time.Millisecond)
	if !grace.Stop() {
		<-grace.C
	}
	graceStarted := false

	for {
		select {
		case item := <-results:
			if len(item.ips) > 0 {
				all = append(all, item.ips...)
				if !graceStarted {
					graceStarted = true
					grace.Reset(200 * time.Millisecond)
				}
			} else if item.err != nil && firstErr == nil {
				firstErr = item.err
			}
		case <-grace.C:
			return finishLookup(host, all, firstErr)
		case <-timer.C:
			if len(all) > 0 {
				return finishLookup(host, all, nil)
			}
			if firstErr == nil {
				firstErr = ctx.Err()
			}
			return nil, firstErr
		}
	}
}

func finishLookup(host string, ips []net.IP, err error) ([]net.IP, error) {
	ips = uniqueIPs(ips)
	if len(ips) == 0 {
		if err == nil {
			err = &net.DNSError{Err: "no addresses", Name: host, IsNotFound: true}
		}
		return nil, err
	}

	dnsCacheMu.Lock()
	dnsCache[host] = dnsCacheEntry{ips: append([]net.IP(nil), ips...), expiry: time.Now().Add(dnsCacheTTL)}
	ip := preferred[host]
	dnsCacheMu.Unlock()
	if ip != nil {
		ips = putFirst(ips, ip)
	}
	return ips, nil
}

func uniqueIPs(ips []net.IP) []net.IP {
	seen := map[string]bool{}
	out := make([]net.IP, 0, len(ips))
	for _, ip := range ips {
		if ip == nil {
			continue
		}
		key := ip.String()
		if seen[key] {
			continue
		}
		seen[key] = true
		out = append(out, ip)
	}
	return out
}

func putFirst(ips []net.IP, first net.IP) []net.IP {
	out := []net.IP{first}
	for _, ip := range ips {
		if !ip.Equal(first) {
			out = append(out, ip)
		}
	}
	return out
}

func lookupDoH(ctx context.Context, host string) ([]net.IP, error) {
	type queryResult struct {
		ips []net.IP
		err error
	}
	results := make(chan queryResult, 2)
	for _, qtype := range []uint16{dnsTypeA, dnsTypeAAAA} {
		go func(qtype uint16) {
			query := dnsQuery(host, qtype)
			response, err := dohRelay(ctx, query)
			if err != nil {
				results <- queryResult{err: err}
				return
			}
			results <- queryResult{ips: parseDNSAnswers(response)}
		}(qtype)
	}

	var ips []net.IP
	var lastErr error
	for range 2 {
		item := <-results
		if len(item.ips) > 0 {
			ips = append(ips, item.ips...)
		} else if item.err != nil {
			lastErr = item.err
		}
	}
	if len(ips) == 0 {
		if lastErr == nil {
			lastErr = errors.New("DNS-over-HTTPS returned no addresses")
		}
		return nil, lastErr
	}
	return ips, nil
}

func dnsQuery(host string, qtype uint16) []byte {
	query := make([]byte, 0, 32+len(host))
	query = binary.BigEndian.AppendUint16(query, 0x4d53)
	query = binary.BigEndian.AppendUint16(query, 0x0100)
	query = binary.BigEndian.AppendUint16(query, 1)
	query = binary.BigEndian.AppendUint16(query, 0)
	query = binary.BigEndian.AppendUint16(query, 0)
	query = binary.BigEndian.AppendUint16(query, 0)
	for _, label := range strings.Split(strings.TrimSuffix(host, "."), ".") {
		if len(label) == 0 || len(label) > 63 {
			continue
		}
		query = append(query, byte(len(label)))
		query = append(query, label...)
	}
	query = append(query, 0)
	query = binary.BigEndian.AppendUint16(query, qtype)
	query = binary.BigEndian.AppendUint16(query, 1)
	return query
}

func parseDNSAnswers(response []byte) []net.IP {
	if len(response) < 12 {
		return nil
	}
	answerCount := int(binary.BigEndian.Uint16(response[6:8]))
	_, _, _, offset, ok := parseDNSQuestion(response)
	if !ok {
		return nil
	}
	var ips []net.IP
	for i := 0; i < answerCount && offset+12 <= len(response); i++ {
		if offset+10 > len(response) {
			break
		}
		if response[offset]&0xc0 != 0xc0 {
			break
		}
		qtype := binary.BigEndian.Uint16(response[offset+2 : offset+4])
		class := binary.BigEndian.Uint16(response[offset+4 : offset+6])
		length := int(binary.BigEndian.Uint16(response[offset+10 : offset+12]))
		offset += 12
		if offset+length > len(response) {
			break
		}
		data := response[offset : offset+length]
		offset += length
		if class == 1 && qtype == dnsTypeA && len(data) == net.IPv4len {
			ips = append(ips, net.IP(append([]byte(nil), data...)))
		} else if class == 1 && qtype == dnsTypeAAAA && len(data) == net.IPv6len {
			ips = append(ips, net.IP(append([]byte(nil), data...)))
		}
	}
	return ips
}

func dialAppleContext(ctx context.Context, network, address string) (net.Conn, error) {
	host, port, err := net.SplitHostPort(address)
	if err != nil {
		return nil, err
	}

	if ip := net.ParseIP(host); ip != nil {
		var dialer net.Dialer
		return dialer.DialContext(ctx, network, address)
	}

	ctx, cancel := context.WithTimeout(ctx, dialBudget)
	defer cancel()
	start := time.Now()
	ips, err := lookupIPs(ctx, host)
	if err != nil {
		var dialer net.Dialer
		return dialer.DialContext(ctx, network, address)
	}

	type dialResult struct {
		conn net.Conn
		ip   net.IP
		err  error
	}
	results := make(chan dialResult, len(ips))
	for _, ip := range ips {
		go func(ip net.IP) {
			dialer := net.Dialer{Timeout: dialBudget, KeepAlive: 30 * time.Second}
			conn, err := dialer.DialContext(ctx, network, net.JoinHostPort(ip.String(), port))
			results <- dialResult{conn: conn, ip: ip, err: err}
		}(ip)
	}

	var lastErr error
	for range ips {
		select {
		case <-ctx.Done():
			return nil, ctx.Err()
		case result := <-results:
			if result.err == nil && result.conn != nil {
				cancel()
				dnsCacheMu.Lock()
				preferred[strings.ToLower(host)] = result.ip
				dnsCacheMu.Unlock()
				log.Printf("apple dial %s via %s after %s", host, result.ip, time.Since(start).Round(time.Millisecond))
				go func() {
					for range len(ips) - 1 {
						left := <-results
						if left.conn != nil {
							_ = left.conn.Close()
						}
					}
				}()
				return result.conn, nil
			}
			lastErr = result.err
		}
	}
	if lastErr == nil {
		lastErr = errors.New("no address connected")
	}
	return nil, lastErr
}

func systemResponse(query []byte, end int, qtype uint16, ips []net.IP) []byte {
	var answers [][]byte
	for _, ip := range ips {
		if qtype == dnsTypeA {
			if v4 := ip.To4(); v4 != nil {
				answers = append(answers, dnsAnswer(qtype, v4))
			}
		} else if ip.To4() == nil {
			if v6 := ip.To16(); v6 != nil {
				answers = append(answers, dnsAnswer(qtype, v6))
			}
		}
	}
	return buildDNSResponse(query, end, dnsRcodeSuccess, answers)
}

func dnsAnswer(qtype uint16, data []byte) []byte {
	record := make([]byte, 0, 12+len(data))
	record = append(record, 0xC0, 0x0C)
	record = binary.BigEndian.AppendUint16(record, qtype)
	record = binary.BigEndian.AppendUint16(record, 1)
	record = binary.BigEndian.AppendUint32(record, 60)
	record = binary.BigEndian.AppendUint16(record, uint16(len(data)))
	record = append(record, data...)
	return record
}

func buildDNSResponse(query []byte, end, rcode int, answers [][]byte) []byte {
	response := make([]byte, 0, 12+(end-12)+len(answers)*32)
	response = append(response, query[0], query[1])
	response = binary.BigEndian.AppendUint16(response, uint16(0x8180|(rcode&0x0F)))
	response = binary.BigEndian.AppendUint16(response, 1)
	response = binary.BigEndian.AppendUint16(response, uint16(len(answers)))
	response = binary.BigEndian.AppendUint16(response, 0)
	response = binary.BigEndian.AppendUint16(response, 0)
	response = append(response, query[12:end]...)
	for _, answer := range answers {
		response = append(response, answer...)
	}
	return response
}

// dohRelay asks all configured DoH servers at once and returns the first valid
// answer. A slow endpoint therefore cannot hold the whole lookup.
func dohRelay(ctx context.Context, query []byte) ([]byte, error) {
	if len(query) < 12 {
		return nil, errors.New("DNS query is too short")
	}

	type result struct {
		answer []byte
		err    error
	}
	results := make(chan result, len(dohEndpoints))
	for _, endpoint := range dohEndpoints {
		go func(endpoint string) {
			request, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, bytes.NewReader(query))
			if err != nil {
				results <- result{err: err}
				return
			}
			request.Header.Set("Content-Type", "application/dns-message")
			request.Header.Set("Accept", "application/dns-message")
			response, err := dohHTTP.Do(request)
			if err != nil {
				results <- result{err: err}
				return
			}
			body, readErr := io.ReadAll(io.LimitReader(response.Body, 65536))
			_ = response.Body.Close()
			if readErr != nil {
				results <- result{err: readErr}
				return
			}
			if response.StatusCode != http.StatusOK {
				results <- result{err: fmt.Errorf("DNS-over-HTTPS server %s returned %s", endpoint, response.Status)}
				return
			}
			if len(body) < 12 || body[0] != query[0] || body[1] != query[1] {
				results <- result{err: fmt.Errorf("DNS-over-HTTPS server %s returned a bad answer", endpoint)}
				return
			}
			body = bytes.Clone(body)
			body[2] &^= 0x02
			results <- result{answer: body}
		}(endpoint)
	}

	var lastErr error
	for range dohEndpoints {
		item := <-results
		if len(item.answer) > 0 {
			return item.answer, nil
		}
		if item.err != nil {
			lastErr = item.err
		}
	}
	if lastErr == nil {
		lastErr = errors.New("no DNS-over-HTTPS server is configured")
	}
	return nil, lastErr
}

func parseDNSQuestion(message []byte) (name string, qtype, qclass uint16, end int, ok bool) {
	if len(message) < 12 {
		return "", 0, 0, 0, false
	}
	off := 12
	labels := make([]string, 0, 4)
	for {
		if off >= len(message) {
			return "", 0, 0, 0, false
		}
		length := int(message[off])
		if length == 0 {
			off++
			break
		}
		if length > 63 || off+1+length > len(message) {
			return "", 0, 0, 0, false
		}
		labels = append(labels, string(message[off+1:off+1+length]))
		off += 1 + length
	}
	if off+4 > len(message) {
		return "", 0, 0, 0, false
	}
	qtype = binary.BigEndian.Uint16(message[off:])
	qclass = binary.BigEndian.Uint16(message[off+2:])
	return strings.Join(labels, "."), qtype, qclass, off + 4, true
}
