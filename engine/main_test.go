package main

import (
	"testing"

	"go.mau.fi/whatsmeow/proto/waE2E"
	"google.golang.org/protobuf/encoding/protowire"
	"google.golang.org/protobuf/proto"
)

func TestSoundMessageWire(t *testing.T) {
	msg, err := soundMessage(&waE2E.StickerMessage{Mimetype: proto.String("image/webp")}, &waE2E.AudioMessage{Seconds: proto.Uint32(3)})
	if err != nil {
		t.Fatal(err)
	}
	b, err := proto.Marshal(msg)
	if err != nil {
		t.Fatal(err)
	}
	num, _, n := protowire.ConsumeTag(b)
	if num != 134 || n != 2 || b[0] != 0xb2 || b[1] != 0x08 {
		t.Fatalf("field %d, bytes %x", num, b[:4])
	}
}
