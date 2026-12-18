module github.com/majd/ipatool-android/mobile

go 1.26.5

require (
	github.com/juju/persistent-cookiejar v1.0.0
	github.com/majd/ipatool/v2 v2.0.0
	github.com/schollz/progressbar/v3 v3.19.1
)

replace github.com/majd/ipatool/v2 => ../ipatool

tool golang.org/x/mobile/cmd/gobind
