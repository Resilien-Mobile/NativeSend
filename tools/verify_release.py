#!/usr/bin/env python3
"""构建、核验并在指定 ADB 设备上回归同一个 NativeSend Release APK。"""

import hashlib
import json
import os
import re
import subprocess
import time
import uuid
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from contextlib import contextmanager
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from threading import Event, Thread
from urllib.parse import parse_qs, urlencode, urlsplit

ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.baidaidai.nativesend"
ACTIVITY = f"{PACKAGE}/.MainActivity"
API = "/api/localsend/v2/"
APK = ROOT / "app/build/outputs/apk/release/app-release.apk"


def require(condition, message):
    """任何断言失败都让回归命令以非零状态退出。"""
    if not condition:
        raise RuntimeError(message)


def build_release():
    """用本地密钥签名，校验证书与 APK 中的实际签名一致。"""
    for filename in ("NativeSend.jks", "key.txt"):
        require((ROOT / filename).is_file(), f"缺少 {filename}，请恢复原始签名材料")
    subprocess.run(["./gradlew", ":app:assembleRelease", ":app:lintRelease", "test", "--console=plain"],
                   cwd=ROOT, check=True)
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    if not sdk:
        sdk = next(line.split("=", 1)[1] for line in (ROOT / "local.properties").read_text().splitlines()
                   if line.startswith("sdk.dir="))
    tools = max((p for p in (Path(sdk) / "build-tools").iterdir()
                 if re.fullmatch(r"\d+\.\d+\.\d+", p.name) and (p / "apksigner").is_file()),
                key=lambda p: tuple(map(int, p.name.split("."))))
    certificate = subprocess.check_output(["keytool", "-exportcert", "-keystore", "NativeSend.jks",
                                           "-storepass:file", "key.txt", "-alias", "NativeSend"], cwd=ROOT)
    signature = subprocess.check_output([tools / "apksigner", "verify", "--print-certs", APK], text=True)
    require("certificate SHA-256 digest: " + hashlib.sha256(certificate).hexdigest() in signature,
            "APK 与本机 NativeSend.jks 签名不符")
    print(f"Release 签名校验通过  {APK}", flush=True)


def adb(*args, timeout=30):
    """遵循 ANDROID_SERIAL，多台在线设备且未指定时由 ADB 拒绝选择。"""
    return subprocess.check_output(["adb", *map(str, args)], text=True, timeout=timeout).strip()


def launch(*intent):
    """启动宿主或传入 Android 分享 Intent。"""
    result = adb("shell", "am", "start", "-W", "-n", ACTIVITY, *intent)
    require("Status: ok" in result, "Activity 启动失败")


def screen():
    """仅读取当前应用的可见标签和点击位置，避免记录手机上的其他内容。"""
    xml = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    if "</hierarchy>" not in xml:
        return {}
    root = ET.fromstring(xml[xml.index("<hierarchy"):xml.index("</hierarchy>") + len("</hierarchy>")])
    labels = {}
    for node in root.iter("node"):
        if node.get("package") != PACKAGE or node.get("enabled") != "true":
            continue
        for key in ("text", "content-desc"):
            label = node.get(key)
            if label:
                labels[label] = tuple(map(int, re.findall(r"\d+", node.get("bounds"))))
    return labels


def wait_for(*labels):
    """等待当前页面完成切换，超时时不点击其他窗口。"""
    deadline = time.monotonic() + 18
    while time.monotonic() < deadline:
        visible = screen()
        if all(label in visible for label in labels):
            return visible
        if "知道了" in visible:
            raise RuntimeError("NativeSend 出现错误对话框，保留现场供检查")
        time.sleep(0.3)
    raise RuntimeError(f"未找到 NativeSend 控件 {labels}，请检查设备解锁、局域网权限和当前页面")


def tap(visible, label):
    """点击刚刚核对过的应用控件中心。"""
    left, top, right, bottom = visible[label]
    adb("shell", "input", "tap", (left + right) // 2, (top + bottom) // 2)


@contextmanager
def tunnel(direction, port):
    """分配临时端口且只移除本次建立的 ADB 映射。"""
    local = int(adb(direction, "tcp:0", f"tcp:{port}"))
    try:
        yield local
    finally:
        adb(direction, "--remove", f"tcp:{local}")


def request(port, route, payload=None):
    """通过 ADB 转发访问设备上的实际 HTTP 监听器。"""
    client = HTTPConnection("127.0.0.1", port, timeout=25)
    try:
        body = json.dumps(payload).encode() if payload is not None else None
        client.request("POST" if body else "GET", API + route, body, {"Content-Type": "application/json"})
        response = client.getresponse()
        return response.status, json.loads(response.read() or b"{}")
    finally:
        client.close()


def prepare_incoming(port, peer, file_info, action):
    """等待本次样本的弹窗，只操作带随机名称的请求。自动保存开启时直接读取响应。"""
    manifest = {"info": peer, "files": {"test": file_info}}
    title = f"接收来自 {peer['alias']} 的内容？"
    with ThreadPoolExecutor(max_workers=1) as executor:
        pending = executor.submit(request, port, "prepare-upload", manifest)
        while not pending.done():
            visible = screen()
            if title in visible and file_info["fileName"] in visible and action in visible:
                busy, _ = request(port, "prepare-upload", manifest)
                tap(visible, action)
                require(busy == 409, "已有待审批请求时未拒绝并发协商")
                break
        return pending.result()


def verify_approval(port, peer):
    """无正文的清单不会创建本地文件，验证审批、会话互斥及取消。"""
    file_info = {"id": "test", "fileName": peer["alias"] + ".txt", "size": 12, "fileType": "text/plain"}
    status, response = prepare_incoming(port, peer, file_info, "拒绝")
    if status == 403 and "拒绝" in response.get("message", ""):
        print("手动拒绝、并发请求互斥通过", flush=True)
        status, response = prepare_incoming(port, peer, file_info, "接收")
    elif status == 200:
        print("当前开启自动保存，跳过手动审批", flush=True)
    require(status == 200 and response["files"]["test"], f"接收协商失败，HTTP {status}")
    query = urlencode({"sessionId": response["sessionId"]})
    status, _ = request(port, "cancel?" + query, {})
    require(status == 200, "无法取消临时接收会话")
    print("接收协商、会话取消通过", flush=True)


def verify_storage(port, peer):
    """在一次性模拟器上检查真实落盘，保留样本直到该模拟器销毁。"""
    require(adb("get-serialno").startswith("emulator-"), "落盘回归仅限一次性模拟器")
    contents = os.urandom(1024 * 1024 + 173)
    filename = peer["alias"] + ".bin"
    metadata = {"id": "test", "fileName": filename, "fileType": "application/octet-stream",
                "size": len(contents), "sha256": hashlib.sha256(contents).hexdigest()}
    status, response = prepare_incoming(port, peer, metadata, "接收")
    require(status == 200, f"文件协商失败，HTTP {status}")
    query = urlencode({"sessionId": response["sessionId"], "fileId": "test", "token": response["files"]["test"]})
    client = HTTPConnection("127.0.0.1", port, timeout=25)
    try:
        client.request("POST", API + "upload?" + query, contents, {"Content-Type": "application/octet-stream"})
        require(client.getresponse().status == 200, "文件上传失败")
    finally:
        client.close()
    download = "/sdcard/Download/NativeSend/"
    require(subprocess.check_output(["adb", "exec-out", "cat", download + filename]) == contents, "文件不一致")

    sample = "NativeSend 文件接收回归 🌐"
    filename = peer["alias"] + ".txt"
    metadata = {"id": "test", "fileName": filename, "fileType": "text/plain",
                "size": len(sample.encode()), "preview": sample}
    status, _ = prepare_incoming(port, peer, metadata, "接收")
    require(status == 204, "完整短文本未直接保存")
    require(subprocess.check_output(["adb", "exec-out", "cat", download + filename]) == sample.encode(),
            "UTF-8 文本内容不一致")
    tap(wait_for(sample, "复制", "关闭"), "关闭")
    print("文件和 UTF-8 短文本逐字节一致，接收后弹窗通过", flush=True)


class TextReceiver(BaseHTTPRequestHandler):
    """只在本机回环地址接收随机样本文本，核对协商信息和逐字节上传结果。"""

    def do_POST(self):
        route = urlsplit(self.path)
        size = int(self.headers.get("Content-Length", "-1"))
        if not 0 <= size <= 65536:
            self.send_error(400)
            return
        body = self.rfile.read(size)
        response = {}
        if route.path == API + "prepare-upload":
            metadata = json.loads(body)
            files = metadata["files"]
            if len(files) != 1 or metadata["info"]["protocol"] != "http":
                self.send_error(400)
                return
            file_id, item = next(iter(files.items()))
            if (item["fileType"] != "text/plain" or item["size"] != len(self.server.sample)
                    or item.get("preview", "").encode() != self.server.sample):
                self.send_error(400)
                return
            self.server.expected = {"sessionId": ["regression"], "fileId": [file_id], "token": ["sample"]}
            response = {"sessionId": "regression", "files": {file_id: "sample"}}
        elif route.path == API + "upload" and parse_qs(route.query) == self.server.expected and body == self.server.sample:
            self.server.received.set()
        else:
            self.send_error(400)
            return
        content = json.dumps(response).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(content)))
        self.end_headers()
        self.wfile.write(content)

    def log_message(self, *args):
        """不记录含有会话参数的请求路径。"""


def verify_send(port, peer):
    """通过 Android 分享入口注入测试文本，仅向本次 ADB 回环端点发出。"""
    sample = "NativeSend_" + uuid.uuid4().hex
    with HTTPServer(("127.0.0.1", 0), TextReceiver) as receiver, tunnel("reverse", receiver.server_port) as target:
        receiver.sample = sample.encode()
        receiver.expected = None
        receiver.received = Event()
        Thread(target=receiver.serve_forever, daemon=True).start()
        try:
            peer["port"] = target
            status, info = request(port, "register", peer)
            require(status == 200 and info.get("protocol") == "http", "注册设备失败")
            launch("-a", "android.intent.action.SEND", "-t", "text/plain",
                   "--es", "android.intent.extra.TEXT", sample)
            selection = wait_for(f"待发送 · {len(sample)} B", "移除 文本.txt")
            if peer["alias"] not in selection:
                width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
                adb("shell", "input", "swipe", width // 2, height * 3 // 4, width // 2, height // 3, 350)
                selection = wait_for(peer["alias"])
            tap(selection, peer["alias"])
            confirmation = wait_for("发送到 " + peer["alias"], "开始发送", "1 个项目", f"{len(sample)} B")
            tap(confirmation, "开始发送")
            require(receiver.received.wait(15), "未收到预期的上传请求和完整正文")
            wait_for("核心正常")
            print("设备注册、分享入口、HTTP 协商和文本上传通过", flush=True)
        finally:
            receiver.shutdown()


def verify_core_restart(port, original_identity):
    """从中控确认重建核心，检查同一进程内原端口和设备标识仍然有效。"""
    process_id = adb("shell", "pidof", PACKAGE)
    visible = wait_for("核心正常", "选择分享内容")
    tap(visible, "核心正常")
    confirmation = wait_for("强制重启核心？", "取消", "强制重启")
    tap(confirmation, "取消")
    visible = wait_for("核心正常", "选择分享内容")
    tap(visible, "核心正常")
    confirmation = wait_for("强制重启核心？", "强制重启")
    tap(confirmation, "强制重启")
    wait_for("核心正常", "核心已重启")
    status, restarted = request(port, "info")
    require(status == 200 and restarted["fingerprint"] == original_identity["fingerprint"]
            and restarted["port"] == original_identity["port"], "重启核心后身份或监听端口变化")
    require(adb("shell", "pidof", PACKAGE) == process_id, "重启核心不应重启应用进程")
    print("取消、强制重启核心和原端口恢复通过", flush=True)


def verify_device():
    """覆盖安装同签名 APK，验证两次启动、界面导航与 LocalSend 收发。"""
    os.environ["ANDROID_SERIAL"] = adb("get-serialno")
    install = adb("install", "-r", APK, timeout=150)
    require("Success" in install, "安装失败，不自动卸载已有应用")
    launch("-S")
    visible = wait_for("核心正常", "选择分享内容", "设置")
    require("清空" not in visible, "已有待发送内容，停止回归")
    tap(visible, "设置")
    settings = wait_for("设备与网络", "网络端口", "中控")
    labels = list(settings)
    # 直接使用当前设备设置的端口，避免误连同机安装的其他 LocalSend 兼容服务。
    port_label = labels[labels.index("网络端口") + 1]
    listen_port = int(os.environ.get("NATIVESEND_PORT", port_label))
    tap(settings, "中控")
    wait_for("选择分享内容", "核心正常")
    print("Release 安装、启动与导航通过", flush=True)

    with tunnel("forward", listen_port) as port:
        status, info = request(port, "info")
        require(status == 200 and info["version"] == "2.2" and info["protocol"] == "http"
                and info["port"] == listen_port and info["fingerprint"], "LocalSend HTTP 服务信息异常")
        peer = {"alias": "000QA" + uuid.uuid4().hex[:8], "deviceType": "desktop",
                "protocol": "http", "port": 53317, "fingerprint": uuid.uuid4().hex}
        verify_core_restart(port, info)
        verify_approval(port, peer)
        if os.environ.get("NATIVESEND_VERIFY_STORAGE") == "1":
            verify_storage(port, peer)
        verify_send(port, peer)
        # 重启仅清理本次临时设备和待发清单，同时检查安装标识持久化。
        launch("-S")
        wait_for("核心正常", "选择分享内容")
        status, relaunched = request(port, "info")
        require(status == 200 and relaunched["fingerprint"] == info["fingerprint"], "冷启动后设备标识变化")
        print("冷启动后服务可用，设备标识一致", flush=True)


if __name__ == "__main__":
    build_release()
    verify_device()
