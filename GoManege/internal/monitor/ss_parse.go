// ss 输出解析（平台无关的纯字符串处理，便于在任意平台做单测）。
package monitor

import (
	"regexp"
	"strconv"
	"strings"
)

// ssPIDRe 抓 ss 里的 pid=：users:(("device-gateway",pid=1234,fd=6))。
var ssPIDRe = regexp.MustCompile(`pid=(\d+)`)

// parseSSLine 解析 `ss -ltnp` 的一行，返回本地监听端口与该行出现的 PID。
//
// 典型行（列：State Recv-Q Send-Q Local:Port Peer:Port Process）：
//
//	LISTEN 0 4096 0.0.0.0:8000 0.0.0.0:* users:(("device-gateway",pid=1234,fd=6))
//	LISTEN 0 4096    [::]:8083     [::]:* users:(("java",pid=5678,fd=88))
//
// 非 LISTEN 行、或本地地址列解析不出端口时返回 (0, nil)。
// 无权限时 ss 不回传 pid=（users 列为空或缺失），此时 PID 列表为空但端口仍有效。
func parseSSLine(line string) (int, []int) {
	f := strings.Fields(line)
	if len(f) < 4 || !strings.EqualFold(f[0], "LISTEN") {
		return 0, nil
	}
	port := portOfField(f[3])
	if port == 0 {
		return 0, nil
	}
	var pids []int
	for _, m := range ssPIDRe.FindAllStringSubmatch(line, -1) {
		if pid, err := strconv.Atoi(m[1]); err == nil && pid > 0 {
			pids = append(pids, pid)
		}
	}
	return port, pids
}

// portOfField 从 ss 的本地地址列取端口：0.0.0.0:8000 / *:8000 / [::]:8000。
func portOfField(addr string) int {
	i := strings.LastIndex(addr, ":")
	if i < 0 || i == len(addr)-1 {
		return 0
	}
	digits := strings.TrimRight(addr[i+1:], "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ%")
	p, _ := strconv.Atoi(digits)
	return p
}
