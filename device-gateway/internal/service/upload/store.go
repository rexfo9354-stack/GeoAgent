package upload

import (
	"context"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"time"

	"github.com/gogf/gf/v2/encoding/gjson"
	"github.com/gogf/gf/v2/frame/g"

	"device-gateway/internal/gwconfig"
	"device-gateway/internal/service/forward"
)

type progress struct {
	JobCode      string `json:"jobCode"`
	DeviceID     string `json:"deviceId"`
	TransferType string `json:"transferType"`
	TotalChunks  int    `json:"totalChunks"`
	DoneChunks   int    `json:"doneChunks"`
	TotalBytes   int64  `json:"totalBytes"`
	DoneBytes    int64  `json:"doneBytes"`
	Progress     int    `json:"progress"`
	Completed    bool   `json:"completed"`
}

func baseDir(ctx context.Context) string {
	dir := g.Cfg().MustGet(ctx, "upload.dir").String()
	if dir == "" {
		dir = "data/uploads"
	}
	_ = os.MkdirAll(dir, 0o755)
	return dir
}

// HandleChunk MQTT file/upload 或 file/progress
func HandleChunk(ctx context.Context, deviceID string, payload []byte) {
	j := gjson.New(payload)
	jobCode := j.Get("jobCode").String()
	if jobCode == "" {
		jobCode = fmt.Sprintf("%s-%d", deviceID, time.Now().Unix())
	}
	chunkIndex := j.Get("chunkIndex").Int()
	totalChunks := j.Get("totalChunks").Int()
	if totalChunks <= 0 {
		totalChunks = 1
	}
	chunkData := j.Get("data").Bytes()
	if len(chunkData) == 0 {
		chunkData = payload
	}
	dir := filepath.Join(baseDir(ctx), jobCode)
	_ = os.MkdirAll(dir, 0o755)
	file := filepath.Join(dir, fmt.Sprintf("%06d.part", chunkIndex))
	_ = os.WriteFile(file, chunkData, 0o644)

	done := countParts(dir)
 prog := progress{
		JobCode:      jobCode,
		DeviceID:     deviceID,
		TransferType: j.Get("transferType").String(),
		TotalChunks:  totalChunks,
		DoneChunks:   done,
		TotalBytes:   j.Get("totalBytes").Int64(),
		DoneBytes:    j.Get("doneBytes").Int64(),
		Progress:     int(float64(done) / float64(totalChunks) * 100),
		Completed:    done >= totalChunks,
	}
	if prog.TransferType == "" {
		prog.TransferType = "chunk_upload"
	}
	if prog.Completed {
		_ = mergeParts(ctx, dir, filepath.Join(baseDir(ctx), jobCode+".bin"))
	}
	reportProgress(ctx, prog)
}

func countParts(dir string) int {
	entries, err := os.ReadDir(dir)
	if err != nil {
		return 0
	}
	n := 0
	for _, e := range entries {
		if filepath.Ext(e.Name()) == ".part" {
			n++
		}
	}
	return n
}

func mergeParts(ctx context.Context, dir, out string) error {
	entries, err := os.ReadDir(dir)
	if err != nil {
		return err
	}
	f, err := os.Create(out)
	if err != nil {
		return err
	}
	defer f.Close()
	for _, e := range entries {
		if filepath.Ext(e.Name()) != ".part" {
			continue
		}
		b, err := os.ReadFile(filepath.Join(dir, e.Name()))
		if err != nil {
			return err
		}
		if _, err = f.Write(b); err != nil {
			return err
		}
	}
	g.Log().Infof(ctx, "upload merged job=%s -> %s", dir, out)
	return nil
}

func reportProgress(ctx context.Context, p progress) {
	body, _ := json.Marshal(p)
	url := g.Cfg().MustGet(ctx, "platform.transferUrl").String()
	if url == "" {
		url = g.Cfg().MustGet(ctx, "platform.ingestUrl").String()
		url = replacePath(url, "/mag/stream/transfer/progress")
	}
	key := gwconfig.IngestKey(g.Cfg().MustGet(ctx, "platform.gatewayKey").String())
	forward.PostJSON(ctx, url, key, body)
}

func replacePath(ingestURL, path string) string {
	// crude: http://host:8083/mag/stream/ingest -> transfer/progress
	if ingestURL == "" {
		return "http://127.0.0.1:8083" + path
	}
	idx := len(ingestURL)
	for i := len(ingestURL) - 1; i >= 0; i-- {
		if ingestURL[i] == '/' {
			idx = i
			break
		}
	}
	return ingestURL[:idx] + path
}
