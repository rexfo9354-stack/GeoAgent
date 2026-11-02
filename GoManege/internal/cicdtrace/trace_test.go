package cicdtrace

import "testing"

func TestResolveServices(t *testing.T) {
	got := ResolveServices([]string{
		"mag-v2/web/src/views/a.vue",
		"mag-v2/backend/mag-agent-service/src/A.java",
	})
	want := []string{"mag-front", "mag-agent-service", "mag-model-gateway"}
	if len(got) != len(want) {
		t.Fatalf("got %v", got)
	}
	for i := range want {
		if got[i] != want[i] {
			t.Fatalf("got %v want %v", got, want)
		}
	}

	shared := ResolveServices([]string{"mag-v2/backend/pom.xml"})
	if len(shared) != 13 || shared[0] != "mag-server" {
		t.Fatalf("shared java = %v", shared)
	}
	if len(ResolveServices([]string{"docs/README.md", "script/docker/docker-compose.mag-stack.yml"})) != 0 {
		t.Fatal("docs and compose should not select a service")
	}
}

func TestCIJobsAndModules(t *testing.T) {
	files := []string{"GoManege/static/cicd.html", "device-gateway/main.go"}
	jobs := CIJobs(files)
	if len(jobs) != 1 || jobs[0] != "go" {
		t.Fatalf("jobs %v", jobs)
	}
	mods := Modules(files, ResolveServices(files))
	if len(mods) != 2 || mods[0] != "device-gateway" || mods[1] != "GoManege" {
		t.Fatalf("modules %v", mods)
	}
}

func TestWillDeploy(t *testing.T) {
	if !WillDeploy("main", nil) {
		t.Fatal("main")
	}
	if WillDeploy("fix/x", nil) {
		t.Fatal("branch")
	}
	if !WillDeploy("HEAD", []string{"v1.2.0"}) {
		t.Fatal("tag")
	}
	if WillDeploy("HEAD", []string{"latest"}) {
		t.Fatal("non v tag")
	}
}
