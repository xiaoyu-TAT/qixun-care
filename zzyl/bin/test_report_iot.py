"""模拟 MQTT 客户端验证课程上报工具，测试不连接云端。"""

import asyncio
import json
from pathlib import Path
from unittest.mock import MagicMock

import paho.mqtt.client as mqtt
import pytest
import report_iot as sender


@pytest.fixture
def device_dir(tmp_path: Path, monkeypatch: pytest.MonkeyPatch) -> Path:
    """用临时目录隔离测试与开发者自己的设备配置。"""
    monkeypatch.setattr(sender, "ROOT", tmp_path)
    host = "demo.st1.iotda-app.cn-east-3.myhuaweicloud.com"
    (tmp_path / ".env").write_text("ZZYL_IOT_ENDPOINT=" + host + "\n")
    directory = tmp_path / ".local" / "iot"
    directory.mkdir(parents=True)
    (directory / "smoke.json").write_text(
        json.dumps({"iotId": "example", "secret": "fixture-only"})
    )
    return directory


def test_preview_without_local_settings(
    tmp_path: Path, monkeypatch: pytest.MonkeyPatch, capsys: pytest.CaptureFixture[str]
) -> None:
    """离线预览覆盖三款设备及课堂使用的服务标识。"""
    monkeypatch.setattr(sender, "ROOT", tmp_path)
    assert (
        asyncio.run(
            sender.run(
                [
                    "smoke",
                    "watch",
                    "sleep",
                    "--preview",
                    "--temperature",
                    "56",
                    "--pulse",
                    "58",
                    "--smoke-alarm",
                ]
            )
        )
        == 0
    )
    reports = [
        json.loads(line)["services"][0] for line in capsys.readouterr().out.splitlines()
    ]
    assert [r["service_id"] for r in reports] == [
        "somke_services",
        "watch_services",
        "sleep_services",
    ]
    assert reports[0]["properties"]["SmokeSensorState"] is True
    assert reports[0]["properties"]["IndoorTemperature"] == 56
    assert (
        reports[1]["properties"]["HeartRate"]
        == reports[2]["properties"]["HeartRate"]
        == 58
    )


@pytest.mark.parametrize("acknowledged", [True, False])
def test_publish_confirmation(
    device_dir: Path,
    monkeypatch: pytest.MonkeyPatch,
    capsys: pytest.CaptureFixture[str],
    acknowledged: bool,
) -> None:
    """只在收到发布确认后报告成功，断开前释放网络线程。"""
    factory = MagicMock()
    monkeypatch.setattr(mqtt, "Client", factory)
    client = factory.return_value
    client.loop_start.side_effect = lambda: client.on_connect(
        client, None, None, 0, None
    )
    client.publish.return_value.is_published.return_value = acknowledged
    assert asyncio.run(sender.run(["smoke"])) == (0 if acknowledged else 1)
    client.connect.assert_called_once_with(
        "demo.st1.iotda-device.cn-east-3.myhuaweicloud.com", 8883, 60
    )
    client.tls_set_context.assert_called_once()
    assert (
        client.publish.call_args.args[0] == "$oc/devices/example/sys/properties/report"
    )
    assert client.publish.call_args.kwargs["qos"] == 1
    client.disconnect.assert_called_once()
    client.loop_stop.assert_called_once()
    out, err = capsys.readouterr()
    assert "fixture-only" not in out + err
    assert "example" not in out + err


def test_failed_connection_skips_publish(
    device_dir: Path, monkeypatch: pytest.MonkeyPatch
) -> None:
    """连接未获平台接受时，跳过发布并归还线程。"""
    factory = MagicMock()
    monkeypatch.setattr(mqtt, "Client", factory)
    client = factory.return_value
    client.loop_start.side_effect = lambda: client.on_connect(
        client, None, None, 5, None
    )
    client.is_connected.return_value = False
    assert asyncio.run(sender.run(["smoke", "smoke"])) == 1
    factory.assert_called_once()
    client.publish.assert_not_called()
    client.loop_stop.assert_called_once()


def test_missing_or_invalid_settings(
    device_dir: Path, monkeypatch: pytest.MonkeyPatch
) -> None:
    """不向错误的地址发送设备配置。"""
    factory = MagicMock()
    monkeypatch.setattr(mqtt, "Client", factory)
    assert asyncio.run(sender.run(["sleep"])) == 1
    (device_dir / "smoke.json").write_text("{}")
    assert asyncio.run(sender.run(["smoke"])) == 1
    (sender.ROOT / ".env").write_text("ZZYL_IOT_ENDPOINT=localhost\n")
    with pytest.raises(ValueError):
        sender.device_host()
    factory.assert_not_called()
