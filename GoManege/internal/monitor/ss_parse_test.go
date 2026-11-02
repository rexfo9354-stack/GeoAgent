package monitor

import "testing"

// 真实 `ss -ltnp` 输出片段（Ubuntu 22.04 / iproute2）。
func TestParseSSLine(t *testing.T) {
	cases := []struct {
		name string
		line string
		port int
		pids []int
	}{
		{
			name: "ipv4 单进程",
			line: `LISTEN 0      4096         0.0.0.0:8000       0.0.0.0:*    users:(("device-gateway",pid=1234,fd=6))`,
			port: 8000,
			pids: []int{1234},
		},
		{
			name: "ipv6 通配",
			line: `LISTEN 0      100          [::]:8083          [::]:*    users:(("java",pid=5678,fd=88))`,
			port: 8083,
			pids: []int{5678},
		},
		{
			name: "星号通配",
			line: `LISTEN 0      100                *:18831            *:*    users:(("mosquitto",pid=42,fd=5))`,
			port: 18831,
			pids: []int{42},
		},
		{
			name: "SO_REUSEPORT 多进程",
			line: `LISTEN 0      4096         0.0.0.0:8090       0.0.0.0:*    users:(("gomanege",pid=10,fd=3),("gomanege",pid=11,fd=3))`,
			port: 8090,
			pids: []int{10, 11},
		},
		{
			name: "无权限：users 缺失",
			line: `LISTEN 0      4096         0.0.0.0:8000       0.0.0.0:*`,
			port: 8000,
			pids: nil,
		},
		{
			name: "表头",
			line: `State  Recv-Q Send-Q Local Address:Port  Peer Address:Port Process`,
			port: 0,
			pids: nil,
		},
		{
			name: "非监听行",
			line: `ESTAB  0      0      127.0.0.1:8000    127.0.0.1:51234 users:(("device-gateway",pid=1234,fd=9))`,
			port: 0,
			pids: nil,
		},
		{
			name: "空行",
			line: ``,
			port: 0,
			pids: nil,
		},
		// 以下三行取自 WSL Ubuntu 真实 `ss -ltnp` 输出（非 root，故无 pid）
		{
			name: "真实：表头 PortProcess 粘连",
			line: `State  Recv-Q Send-Q  Local Address:Port  Peer Address:PortProcess`,
			port: 0,
			pids: nil,
		},
		{
			name: "真实：带 zone 的回环地址",
			line: `LISTEN 0      4096    127.0.0.53%lo:53         0.0.0.0:*          `,
			port: 53,
			pids: nil,
		},
		{
			name: "真实：普通公网绑定",
			line: `LISTEN 0      4096          0.0.0.0:12222      0.0.0.0:*          `,
			port: 12222,
			pids: nil,
		},
	}

	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			port, pids := parseSSLine(c.line)
			if port != c.port {
				t.Fatalf("port = %d, want %d", port, c.port)
			}
			if len(pids) != len(c.pids) {
				t.Fatalf("pids = %v, want %v", pids, c.pids)
			}
			for i := range pids {
				if pids[i] != c.pids[i] {
					t.Fatalf("pids = %v, want %v", pids, c.pids)
				}
			}
		})
	}
}

func TestPortOfField(t *testing.T) {
	cases := map[string]int{
		"0.0.0.0:8000": 8000,
		"*:18831":      18831,
		"[::]:8083":    8083,
		"[::1]:8092":   8092,
		"127.0.0.1:54": 54,
		"Local":        0,
		"":             0,
		"0.0.0.0:*":    0,
	}
	for in, want := range cases {
		if got := portOfField(in); got != want {
			t.Errorf("portOfField(%q) = %d, want %d", in, got, want)
		}
	}
}
