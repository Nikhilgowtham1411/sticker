// Sends one sound sticker through a linked-device WhatsApp session (unofficial, uses whatsmeow).
// Output lines for the app: CODE <pairing code>, STATUS <text>, OK, ERR <text>.
package main

import (
	"context"
	"flag"
	"fmt"
	"net"
	"os"
	"path/filepath"
	"strings"
	"time"

	"go.mau.fi/whatsmeow"
	"go.mau.fi/whatsmeow/proto/waE2E"
	"go.mau.fi/whatsmeow/store/sqlstore"
	"go.mau.fi/whatsmeow/types"
	"go.mau.fi/whatsmeow/types/events"
	"google.golang.org/protobuf/encoding/protowire"
	"google.golang.org/protobuf/proto"
	_ "modernc.org/sqlite"
)

func fail(format string, a ...any) {
	fmt.Println("ERR " + strings.ReplaceAll(fmt.Sprintf(format, a...), "\n", " "))
	os.Exit(1)
}

// Android has no /etc/resolv.conf, so ask the DNS servers the app passes in.
func useDNS(list string) {
	servers := strings.Split(list+",8.8.8.8,1.1.1.1", ",")
	next := 0
	net.DefaultResolver = &net.Resolver{PreferGo: true, Dial: func(ctx context.Context, network, _ string) (net.Conn, error) {
		for servers[next%len(servers)] == "" {
			next++
		}
		s := servers[next%len(servers)]
		next++
		var d net.Dialer
		return d.DialContext(ctx, network, net.JoinHostPort(s, "53"))
	}}
}

// Message{134: FutureProofMessage{1: Message{26: StickerMessage + {24, 25, 26: AudioMessage}}}}
func soundMessage(sticker *waE2E.StickerMessage, audio *waE2E.AudioMessage) (*waE2E.Message, error) {
	s, err := proto.Marshal(sticker)
	if err != nil {
		return nil, err
	}
	a, err := proto.Marshal(audio)
	if err != nil {
		return nil, err
	}
	s = protowire.AppendTag(s, 24, protowire.VarintType)
	s = protowire.AppendVarint(s, 0)
	s = protowire.AppendTag(s, 25, protowire.BytesType)
	s = protowire.AppendString(s, "🔊")
	s = protowire.AppendTag(s, 26, protowire.BytesType)
	s = protowire.AppendBytes(s, a)
	wrap := func(num protowire.Number, b []byte) []byte {
		return protowire.AppendBytes(protowire.AppendTag(nil, num, protowire.BytesType), b)
	}
	msg := &waE2E.Message{}
	msg.ProtoReflect().SetUnknown(wrap(134, wrap(1, wrap(26, s))))
	return msg, nil
}

func main() {
	dir := flag.String("dir", ".", "session folder")
	dns := flag.String("dns", "", "comma separated DNS servers")
	phone := flag.String("phone", "", "own number, needed for first link")
	to := flag.String("to", "", "receiver number with country code")
	webp := flag.String("webp", "", "sticker file")
	ogg := flag.String("ogg", "", "Ogg/Opus file")
	seconds := flag.Uint("seconds", 1, "audio length")
	flag.Parse()
	useDNS(*dns)

	stickerData, err := os.ReadFile(*webp)
	if err != nil {
		fail("%v", err)
	}
	audioData, err := os.ReadFile(*ogg)
	if err != nil {
		fail("%v", err)
	}

	ctx, cancel := context.WithTimeout(context.Background(), 4*time.Minute)
	defer cancel()
	db := "file:" + filepath.Join(*dir, "session.db") + "?_pragma=foreign_keys(1)&_pragma=busy_timeout(10000)"
	container, err := sqlstore.New(ctx, "sqlite", db, nil)
	if err != nil {
		fail("session: %v", err)
	}
	device, err := container.GetFirstDevice(ctx)
	if err != nil {
		fail("session: %v", err)
	}
	client := whatsmeow.NewClient(device, nil)

	ready := make(chan struct{}, 1)
	client.AddEventHandler(func(e any) {
		switch e.(type) {
		case *events.Connected:
			select {
			case ready <- struct{}{}:
			default:
			}
		case *events.LoggedOut:
			_ = client.Store.Delete(context.Background())
			fail("WhatsApp nunchi logout ayindi. Malli button nokkandi.")
		case *events.ClientOutdated:
			fail("Engine paatha version ayindi. Kotha APK kavali.")
		}
	})

	var qr <-chan whatsmeow.QRChannelItem
	if client.Store.ID == nil {
		if *phone == "" {
			fail("Mee number ivvandi")
		}
		if qr, err = client.GetQRChannel(ctx); err != nil {
			fail("%v", err)
		}
	}
	fmt.Println("STATUS Connect avutundi...")
	if err = client.Connect(); err != nil {
		fail("Connect avvaledu: %v", err)
	}
	if qr != nil {
		select {
		case item := <-qr:
			if item.Event != "code" {
				fail("Link start avvaledu: %s", item.Event)
			}
		case <-ctx.Done():
			fail("Time ayipoyindi")
		}
		code, err := client.PairPhone(ctx, *phone, true, whatsmeow.PairClientChrome, "Chrome (Linux)")
		if err != nil {
			fail("Pairing code raaledu: %v", err)
		}
		fmt.Println("CODE " + code)
		go func() {
			for range qr {
			}
		}()
	}
	select {
	case <-ready:
	case <-ctx.Done():
		fail("Time ayipoyindi. Malli try cheyandi.")
	}
	time.Sleep(3 * time.Second)
	fmt.Println("STATUS Upload avutundi...")

	su, err := client.Upload(ctx, stickerData, whatsmeow.MediaImage)
	if err != nil {
		fail("Sticker upload: %v", err)
	}
	au, err := client.Upload(ctx, audioData, whatsmeow.MediaAudio)
	if err != nil {
		fail("Audio upload: %v", err)
	}
	now := time.Now()
	msg, err := soundMessage(&waE2E.StickerMessage{
		URL: proto.String(su.URL), DirectPath: proto.String(su.DirectPath), MediaKey: su.MediaKey,
		FileEncSHA256: su.FileEncSHA256, FileSHA256: su.FileSHA256, FileLength: proto.Uint64(su.FileLength),
		Mimetype: proto.String("image/webp"), Width: proto.Uint32(512), Height: proto.Uint32(512),
		IsAnimated: proto.Bool(true), MediaKeyTimestamp: proto.Int64(now.Unix()), StickerSentTS: proto.Int64(now.UnixMilli()),
	}, &waE2E.AudioMessage{
		URL: proto.String(au.URL), DirectPath: proto.String(au.DirectPath), MediaKey: au.MediaKey,
		FileEncSHA256: au.FileEncSHA256, FileSHA256: au.FileSHA256, FileLength: proto.Uint64(au.FileLength),
		Mimetype: proto.String("audio/ogg; codecs=opus"), Seconds: proto.Uint32(uint32(*seconds)),
		PTT: proto.Bool(false), MediaKeyTimestamp: proto.Int64(now.Unix()),
	})
	if err != nil {
		fail("%v", err)
	}
	if _, err = client.SendMessage(ctx, types.NewJID(*to, types.DefaultUserServer), msg); err != nil {
		fail("Send avvaledu: %v", err)
	}
	time.Sleep(4 * time.Second)
	client.Disconnect()
	fmt.Println("OK")
}
