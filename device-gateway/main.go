package main

import (
	"github.com/gogf/gf/v2/os/gctx"

	"device-gateway/internal/cmd"
)

func main() {
	cmd.Main.Run(gctx.GetInitCtx())
}
