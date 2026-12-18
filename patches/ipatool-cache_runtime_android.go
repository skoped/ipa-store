//go:build android

package unicorn

import (
	"context"
	"fmt"
	"os"
)

type runtimePaths struct {
	library      string
	dependencies []string
}

// cachedRuntimePaths returns the Unicorn library that the Android app bundles
// in its native library directory. The library is built from the patched
// Unicorn source with the NDK and loaded through dlopen by purego.
func cachedRuntimePaths(ctx context.Context) (runtimePaths, error) {
	if err := ctx.Err(); err != nil {
		return runtimePaths{}, fmt.Errorf("load Unicorn library: %w", err)
	}

	library := os.Getenv("IPATOOL_UNICORN_LIBRARY")
	if library == "" {
		library = "libunicorn.so"
	}

	return runtimePaths{library: library, dependencies: nil}, nil
}
