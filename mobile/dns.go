package mobile

import (
	"bytes"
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

// Some networks and DNS filters block Apple's software update host
// (updates.cdn-apple.com) and return "no such host". The core resolves names
// through a small local DNS server: it asks the phone's resolver first, and
// when that fails it asks a DNS-over-HTTPS server by IP address.

const (
	dnsTypeA    = 1
	dnsTypeAAAA = 28

	dnsRcodeSuccess  = 0
	dnsRcodeServFail = 2
)

var (
	// systemResolver is the resolver of the app before the fallback is installed.
	// On Android it uses the phone's system resolver through cgo.
	systemResolver = net.DefaultResolver

	// lookupSystem resolves a host name with the phone's resolver.
	lookupSystem = func(ctx context.Context, host string) ([]net.IP, error) {
		return systemResolver.LookupIP(ctx, "ip", host)
	}

	// dohEndpoints are DNS-over-HTTPS servers that need no DNS lookup to reach.
	dohEndpoints = []string{
		"https://1.1.1.1/dns-query",
		"https://8.8.8.8/dns-query",
		"https://[2606:4700:4700::1111]/dns-query",
		"https://[2001:4860:4860::8888]/dns-query",
	}

	dohHTTP = &http.Client{
		Timeout: 6 * time.Second,
		Transport: &http.Transport{
			ForceAttemptHTTP2: true,
			MaxIdleConns:      4,
			IdleConnTimeout:   60 * time.Second,
		},
	}

	dnsOnce       sync.Once
	dnsInstallErr error
	dnsServerAddr string
)

// installDNSFallback points the Go network resolver at a local DNS server that
// falls back to DNS-over-HTTPS when the phone's resolver fails.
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

// answerDNSQuery answers one DNS query from the phone's resolver or a DoH server.
func answerDNSQuery(query []byte) []byte {
	name, qtype, _, end, ok := parseDNSQuestion(query)
	if !ok {
		return nil
	}

	if (qtype == dnsTypeA || qtype == dnsTypeAAAA) && name != "" {
		ctx, cancel := context.WithTimeout(context.Background(), 3*time.Second)
		ips, err := lookupSystem(ctx, name)
		cancel()

		if err == nil {
			return systemResponse(query, end, qtype, ips)
		}
	}

	ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
	defer cancel()

	if response, err := dohRelay(ctx, query); err == nil {
		return response
	}

	if name == "" {
		return nil
	}

	return buildDNSResponse(query, end, dnsRcodeServFail, nil)
}

// systemResponse builds a DNS answer from addresses that the phone resolved.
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

// dnsAnswer builds one answer record that points to the question name at offset 12.
func dnsAnswer(qtype uint16, data []byte) []byte {
	record := make([]byte, 0, 12+len(data))
	record = append(record, 0xC0, 0x0C)
	record = binary.BigEndian.AppendUint16(record, qtype)
	record = binary.BigEndian.AppendUint16(record, 1) // class IN
	record = binary.BigEndian.AppendUint32(record, 60)
	record = binary.BigEndian.AppendUint16(record, uint16(len(data)))
	record = append(record, data...)

	return record
}

// buildDNSResponse echoes the question and adds the answers.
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

// dohRelay sends the DNS query to a DNS-over-HTTPS server and returns its answer.
func dohRelay(ctx context.Context, query []byte) ([]byte, error) {
	if len(query) < 12 {
		return nil, errors.New("DNS query is too short")
	}

	var lastErr error

	for _, endpoint := range dohEndpoints {
		request, err := http.NewRequestWithContext(ctx, http.MethodPost, endpoint, bytes.NewReader(query))
		if err != nil {
			lastErr = err
			continue
		}

		request.Header.Set("Content-Type", "application/dns-message")
		request.Header.Set("Accept", "application/dns-message")

		response, err := dohHTTP.Do(request)
		if err != nil {
			lastErr = err
			continue
		}

		body, readErr := io.ReadAll(io.LimitReader(response.Body, 65536))
		_ = response.Body.Close()

		if readErr != nil {
			lastErr = readErr
			continue
		}

		if response.StatusCode != http.StatusOK {
			lastErr = fmt.Errorf("DNS-over-HTTPS server %s returned %s", endpoint, response.Status)
			continue
		}

		if len(body) < 12 || body[0] != query[0] || body[1] != query[1] {
			lastErr = fmt.Errorf("DNS-over-HTTPS server %s returned a bad answer", endpoint)
			continue
		}

		answer := bytes.Clone(body)
		answer[2] &^= 0x02 // the answer is not cut short; do not ask for TCP

		return answer, nil
	}

	if lastErr == nil {
		lastErr = errors.New("no DNS-over-HTTPS server is configured")
	}

	return nil, lastErr
}

// parseDNSQuestion reads the host name and type from a DNS query.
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
