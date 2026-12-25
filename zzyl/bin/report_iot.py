#!/usr/bin/env python3
"""为每台选中的 IoTDA 测试设备模拟一次属性上报，支持离线预览。"""

import argparse
import asyncio
import hmac
import json
import re
import ssl
import sys
from datetime import UTC, datetime
from pathlib import Path
from threading import Event

import paho.mqtt.client as mqtt
from paho.mqtt.enums import CallbackAPIVersion

ROOT = Path(__file__).resolve().parents[1]


def device_host() -> str:
    """从本机应用接入域名推导同一实例的 MQTT 域名。"""
    with (ROOT / ".env").open(encoding="utf-8") as config:
        host = next(
            (
                line.partition("=")[2].strip()
                for line in config
                if line.startswith("ZZYL_IOT_ENDPOINT=")
            ),
            "",
        )
    if not re.fullmatch(
        r"(?:[a-z0-9-]+\.)+iotda-app\.[a-z0-9-]+\.myhuaweicloud\.com", host
    ):
        raise ValueError("请检查应用接入域名。")
    return host.replace(".iotda-app.", ".iotda-device.")


def payload(name: str, now: datetime, args: argparse.Namespace) -> str:
    """根据设备类型生成符合物模型的属性消息。"""
    event_time = now.strftime("%Y%m%dT%H%M%SZ")
    # 烟感服务标识与云端物模型保持一致，保留 somke 拼写。
    samples = {
        "watch": (
            "watch_services",
            {
                "BodyTemp": 36,
                "HeartRate": args.pulse,
                "xueyang": 97,
                "BatteryPercentage": 90,
            },
        ),
        "smoke": (
            "somke_services",
            {
                "CurrentHumidity": 45,
                "IndoorTemperature": args.temperature,
                "SmokeSensorState": args.smoke_alarm,
            },
        ),
        "sleep": (
            "sleep_services",
            {
                "BedTime": event_time,
                "BedExitCount": 1,
                "SleepPhaseState": 2,
                "HeartRate": args.pulse,
                "RespiratoryRate": 18,
            },
        ),
    }
    service, values = samples[name]
    return json.dumps(
        {
            "services": [
                {"service_id": service, "event_time": event_time, "properties": values}
            ]
        }
    )


def publish(name: str, now: datetime, message: str) -> None:
    """用设备自身的密钥完成 MQTT 鉴权，等待 QoS 1 发布确认。"""
    host = device_host()
    data = json.loads(
        (ROOT / ".local" / "iot" / f"{name}.json").read_text(encoding="utf-8")
    )
    if not isinstance(data, dict) or any(
        not isinstance(data.get(k), str) or not data[k] for k in ("iotId", "secret")
    ):
        raise ValueError("请检查设备配置。")
    device = data["iotId"]
    stamp = now.strftime("%Y%m%d%H")
    password = hmac.new(stamp.encode(), data["secret"].encode(), "sha256").hexdigest()
    client = mqtt.Client(
        CallbackAPIVersion.VERSION2,
        client_id=f"{device}_0_1_{stamp}",
        protocol=mqtt.MQTTv311,
        reconnect_on_failure=False,
    )
    client.username_pw_set(device, password)
    client.tls_set_context(ssl.create_default_context())
    connected = Event()
    client.on_connect = lambda *_: connected.set()
    client.connect(host, 8883, 60)
    client.loop_start()
    try:
        if not connected.wait(8) or not client.is_connected():
            raise ConnectionError("设备未连接。")
        receipt = client.publish(
            f"$oc/devices/{device}/sys/properties/report", message, qos=1
        )
        receipt.wait_for_publish(timeout=8)
        if not receipt.is_published():
            raise TimeoutError("未收到确认。")
    finally:
        client.disconnect()
        client.loop_stop()


async def run(argv: list[str]) -> int:
    """逐台上报，每个名称最多处理一次。任何失败返回非零退出码。"""
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "devices", nargs="+", choices=["smoke", "sleep", "watch"], help="要模拟的设备类型"
    )
    parser.add_argument("--temperature", type=int, default=24, help="模拟室温")
    parser.add_argument("--smoke-alarm", action="store_true", help="模拟检测到烟雾")
    parser.add_argument("--pulse", type=int, default=76, help="手表和睡眠带的模拟心率")
    parser.add_argument(
        "--preview", action="store_true", help="仅预览，不读取凭证或连接设备"
    )
    args = parser.parse_args(argv)
    result = 0
    for name in dict.fromkeys(args.devices):
        now = datetime.now(UTC)
        message = payload(name, now, args)
        if args.preview:
            print(message)
            continue
        try:
            await asyncio.to_thread(publish, name, now, message)
            print(f"{name} 模拟消息已获 MQTT 确认，请查看设备数据页。")
        except (OSError, ValueError, RuntimeError) as error:
            print(
                f"{name} 上报失败（{type(error).__name__}），请检查本机配置、设备连接及网络。",
                file=sys.stderr,
            )
            result = 1
    return result


if __name__ == "__main__":
    sys.exit(asyncio.run(run(sys.argv[1:])))
