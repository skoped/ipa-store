//go:build !android

package mobile

import (
	"context"
	"encoding/binary"
	"errors"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func dnsQueryForTest(id uint16, name string, qtype uint16) []byte {
	query := []byte{byte(id >> 8), byte(id)}
	query = binary.BigEndian.AppendUint16(query, 0x0100) // standard query, recursion desired
	query = binary.BigEndian.AppendUint16(query, 1)
	query = binary.BigEndian.AppendUint16(query, 0)
	query = binary.BigEndian.AppendUint16(query, 0)
	query = binary.BigEndian.AppendUint16(query, 0)

	for _, label := range splitLabels(name) {
		query = append(query, byte(len(label)))
		query = append(query, label...)
	}

	query = append(query, 0)
	query = binary.BigEndian.AppendUint16(query, qtype)
	query = binary.BigEndian.AppendUint16(query, 1)

	return query
}

func splitLabels(name string) []string {
	var labels []string
	start := 0
	for i := 0; i < len(name); i++ {
		if name[i] == '.' {
			labels = append(labels, name[start:i])
			start = i + 1
		}
	}

	return append(labels, name[start:])
}

// fakeDoH returns a fixed IPv4 address for any A query.
func fakeDoH(t *testing.T, ip net.IP) (*httptest.Server, *int) {
	t.Helper()

	calls := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		calls++
		body, err := io.ReadAll(r.Body)
		if err != nil {
			t.Errorf("read DoH query: %v", err)
			return
		}

		_, qtype, _, end, ok := parseDNSQuestion(body)
		if !ok {
			t.Errorf("DoH query is not valid")
			return
		}

		var answers [][]byte
		if qtype == dnsTypeA {
			answers = append(answers, dnsAnswer(dnsTypeA, ip.To4()))
		}

		w.Header().Set("Content-Type", "application/dns-message")
		_, _ = w.Write(buildDNSResponse(body, end, dnsRcodeSuccess, answers))
	}))

	t.Cleanup(server.Close)

	return server, &calls
}

func TestDNSFallbackUsesPhoneResolverFirst(t *testing.T) {
	oldLookup, oldEndpoints, oldResolver := lookupSystem, dohEndpoints, net.DefaultResolver
	t.Cleanup(func() {
		lookupSystem, dohEndpoints = oldLookup, oldEndpoints
		net.DefaultResolver = oldResolver
		dnsCacheMu.Lock()
		dnsCache = map[string]dnsCacheEntry{}
		preferred = map[string]net.IP{}
		dnsCacheMu.Unlock()
	})

	server, calls := fakeDoH(t, net.IPv4(127, 0, 0, 2))
	dohEndpoints = []string{server.URL}

	lookupSystem = func(ctx context.Context, host string) ([]net.IP, error) {
		if host == "updates.cdn-apple.com" {
			return []net.IP{net.IPv4(127, 0, 0, 1)}, nil
		}

		return nil, errors.New("no such host")
	}

	if err := installDNSFallback(); err != nil {
		t.Fatalf("installDNSFallback: %v", err)
	}

	ips, err := net.DefaultResolver.LookupIP(t.Context(), "ip4", "updates.cdn-apple.com")
	if err != nil {
		t.Fatalf("lookup with phone resolver: %v", err)
	}

	if len(ips) != 2 {
		t.Fatalf("ips = %v, want both raced answers", ips)
	}

	if *calls == 0 {
		t.Fatal("DoH was not raced with the phone resolver")
	}
}

func TestDNSFallbackUsesDoHWhenPhoneResolverFails(t *testing.T) {
	oldLookup, oldEndpoints, oldResolver := lookupSystem, dohEndpoints, net.DefaultResolver
	t.Cleanup(func() {
		lookupSystem, dohEndpoints = oldLookup, oldEndpoints
		net.DefaultResolver = oldResolver
		dnsCacheMu.Lock()
		dnsCache = map[string]dnsCacheEntry{}
		preferred = map[string]net.IP{}
		dnsCacheMu.Unlock()
	})

	server, calls := fakeDoH(t, net.IPv4(127, 0, 0, 1))
	dohEndpoints = []string{server.URL}

	lookupSystem = func(ctx context.Context, host string) ([]net.IP, error) {
		return nil, &net.DNSError{Err: "no such host", Name: host, IsNotFound: true}
	}

	if err := installDNSFallback(); err != nil {
		t.Fatalf("installDNSFallback: %v", err)
	}

	ctx, cancel := context.WithTimeout(t.Context(), 10*time.Second)
	defer cancel()

	ips, err := net.DefaultResolver.LookupIP(ctx, "ip4", "updates.cdn-apple.com")
	if err != nil {
		t.Fatalf("lookup through DoH fallback: %v", err)
	}

	if len(ips) == 0 || !ips[0].Equal(net.IPv4(127, 0, 0, 1)) {
		t.Fatalf("ips = %v, want DoH answer", ips)
	}

	if *calls == 0 {
		t.Fatal("DoH server was not called")
	}

	// A normal TCP dial must use the fallback answer too.
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatalf("listen: %v", err)
	}
	defer listener.Close()

	go func() {
		conn, _ := listener.Accept()
		if conn != nil {
			_ = conn.Close()
		}
	}()

	conn, err := net.DialTimeout("tcp", "updates.cdn-apple.com:"+portOf(t, listener.Addr().String()), 5*time.Second)
	if err != nil {
		t.Fatalf("dial through DoH fallback: %v", err)
	}
	_ = conn.Close()
}

func portOf(t *testing.T, addr string) string {
	t.Helper()

	_, port, err := net.SplitHostPort(addr)
	if err != nil {
		t.Fatalf("split address %q: %v", addr, err)
	}

	return port
}

// TestDNSFallbackLive checks the real DoH servers. Run it with
// IPATOOL_LIVE_DOH=1 go test -run TestDNSFallbackLive ./...
func TestDNSFallbackLive(t *testing.T) {
	if os.Getenv("IPATOOL_LIVE_DOH") == "" {
		t.Skip("set IPATOOL_LIVE_DOH=1 to test the real DoH servers")
	}

	oldLookup := lookupSystem
	t.Cleanup(func() { lookupSystem = oldLookup })
	lookupSystem = func(ctx context.Context, host string) ([]net.IP, error) {
		return nil, &net.DNSError{Err: "no such host", Name: host, IsNotFound: true}
	}

	query := dnsQueryForTest(0x1234, "updates.cdn-apple.com", dnsTypeA)
	response, err := dohRelay(t.Context(), query)
	if err != nil {
		t.Fatalf("dohRelay: %v", err)
	}

	if len(response) < 12 {
		t.Fatalf("response is too short")
	}

	if count := binary.BigEndian.Uint16(response[6:]); count == 0 {
		t.Fatalf("response has no answers: %x", response)
	}
}
