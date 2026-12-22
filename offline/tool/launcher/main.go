// سجّل-بياناتك — the one file the employee double-clicks.
//
// The page it opens is compiled into this program, so nothing on disk shows the form, the
// validation or the file format before it runs. At run time the page is written to a temporary
// file with a random name, marked hidden, opened with mshta, and deleted the moment mshta exits.
// The .txt the employee sends is written next to this program, not in the temporary folder.
package main

import (
	"bytes"
	"compress/gzip"
	"crypto/rand"
	_ "embed"
	"encoding/hex"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"syscall"
	"unsafe"
)

// The page is stored compressed, so the form, the validation and the file format are not sitting
// inside the program as readable text.
//
//go:embed tool.hta.gz
var packed []byte

func unpack() ([]byte, error) {
	zr, err := gzip.NewReader(bytes.NewReader(packed))
	if err != nil {
		return nil, err
	}
	defer zr.Close()
	return io.ReadAll(zr)
}

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
	msgBox   = user32.NewProc("MessageBoxW")
	setAttr  = kernel32.NewProc("SetFileAttributesW")
)

const (
	mbIconError = 0x10
	fileHidden  = 0x2
)

func message(title, text string) {
	t, _ := syscall.UTF16PtrFromString(text)
	c, _ := syscall.UTF16PtrFromString(title)
	msgBox.Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(c)), mbIconError)
}

func hide(path string) {
	p, err := syscall.UTF16PtrFromString(path)
	if err != nil {
		return
	}
	setAttr.Call(uintptr(unsafe.Pointer(p)), fileHidden)
}

func tempPage() (string, error) {
	base := os.Getenv("LOCALAPPDATA")
	if base == "" {
		base = os.Getenv("TEMP")
	}
	dir := filepath.Join(base, "court-tool")
	if err := os.MkdirAll(dir, 0o755); err != nil {
		dir = os.Getenv("TEMP")
	}
	buf := make([]byte, 8)
	rand.Read(buf)
	name := "t-" + hex.EncodeToString(buf) + ".hta"
	path := filepath.Join(dir, name)
	page, err := unpack()
	if err != nil {
		return "", err
	}
	if err := os.WriteFile(path, page, 0o644); err != nil {
		return "", err
	}
	hide(path)
	return path, nil
}

func main() {
	exe, err := os.Executable()
	if err != nil {
		message("سجّل بياناتك", "مش قادر ألاقي مكان البرنامج. حط البرنامج في فولدر عادي على الديسكتوب أو في Downloads وجرّب تاني.")
		return
	}
	ownFolder := filepath.Dir(exe)

	mshta := filepath.Join(os.Getenv("SystemRoot"), "System32", "mshta.exe")
	if _, err := os.Stat(mshta); err != nil {
		message("سجّل بياناتك", "مش لاقي أداة ويندوز اللي بتشغّل الصفحة (mshta). الجهاز محتاج نسخة ويندوز كاملة، أو فيه سياسة مانعة التشغيل. كلّم مسؤول الـ IT.")
		return
	}

	pagePath, err := tempPage()
	if err != nil {
		message("سجّل بياناتك", "مش قادر أجهّز الصفحة على الجهاز ده: "+err.Error())
		return
	}
	defer os.Remove(pagePath)

	cmd := exec.Command(mshta, pagePath)
	cmd.Env = append(os.Environ(), "COURT_OUT="+ownFolder)
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	if err := cmd.Start(); err != nil {
		message("سجّل بياناتك", "الصفحة مفتتحتش: "+err.Error())
		return
	}
	cmd.Wait()
}
