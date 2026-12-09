#!/bin/sh
set -ex
[ -f go.mod ] || go mod init stickerengine
go get go.mau.fi/whatsmeow@latest modernc.org/sqlite@latest google.golang.org/protobuf@latest
go mod tidy
go mod vendor
python3 patch.py
go test -mod=vendor ./...
CGO_ENABLED=0 GOOS=android GOARCH=arm64 go build -mod=vendor -trimpath -ldflags="-s -w" -o out/libsender.so .
