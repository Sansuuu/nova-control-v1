"""Unit and loopback verification tests for NovaRestrain pc-server."""

from __future__ import annotations

import socket
import struct
import threading
import time

from protocol import (
    PACKET_FORMAT,
    PACKET_SIZE,
    Button,
    ControllerMode,
    ControllerState,
    float_to_int16,
    float_to_uint8,
)
from server import DryRunBackend, NovaRestrainServer, build_discover_response


def test_discover_response_format() -> None:
    reply = build_discover_response().decode("utf-8")
    parts = reply.split("|")
    assert parts[0] == "NOVARESTRAIN_HERE"
    assert len(parts) == 3
    assert parts[1]
    assert parts[2]


def test_packet_layout_and_roundtrip() -> None:
    assert PACKET_SIZE == 16
    assert struct.calcsize(PACKET_FORMAT) == 16

    original = ControllerState(
        mode=ControllerMode.PLAYSTATION,
        buttons=int(Button.A | Button.RB | Button.GUIDE | Button.DPAD_UP | Button.DPAD_RIGHT),
        lx=-32768,
        ly=32767,
        rx=12345,
        ry=-12345,
        lt=200,
        rt=255,
        seq=42,
    )
    raw = original.pack()
    assert len(raw) == 16
    # Verify exact little-endian byte positions
    assert raw[0] == 1
    assert int.from_bytes(raw[1:5], "little", signed=False) == original.buttons
    assert int.from_bytes(raw[5:7], "little", signed=True) == -32768
    assert int.from_bytes(raw[7:9], "little", signed=True) == 32767
    assert int.from_bytes(raw[9:11], "little", signed=True) == 12345
    assert int.from_bytes(raw[11:13], "little", signed=True) == -12345
    assert raw[13] == 200
    assert raw[14] == 255
    assert raw[15] == 42

    decoded = ControllerState.unpack(raw)
    assert decoded == original


def test_clamping_and_scaling() -> None:
    assert float_to_int16(1.5) == 32767
    assert float_to_int16(-1.5) == -32768
    assert float_to_int16(0.0) == 0
    assert float_to_uint8(1.5) == 255
    assert float_to_uint8(-0.2) == 0

    clamped = ControllerState(mode=255, lx=99999, ly=-99999, lt=500, rt=-10).pack()
    decoded = ControllerState.unpack(clamped)
    assert decoded.lx == 32767
    assert decoded.ly == -32768
    assert decoded.lt == 255
    assert decoded.rt == 0


def test_udp_loopback_with_dry_run_backend() -> None:
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.bind(("127.0.0.1", 0))
    port = sock.getsockname()[1]
    backend = DryRunBackend()
    received: list[ControllerState] = []

    def receiver() -> None:
        sock.settimeout(2.0)
        for _ in range(3):
            data, _ = sock.recvfrom(1024)
            state = ControllerState.unpack(data)
            backend.apply(state)
            received.append(state)

    t = threading.Thread(target=receiver, daemon=True)
    t.start()

    sender = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    try:
        for seq in range(3):
            pkt = ControllerState(
                mode=ControllerMode.XBOX_360,
                buttons=int(Button.A | Button.START),
                lx=1000 * seq,
                ly=-1000 * seq,
                lt=50 * seq,
                rt=255,
                seq=seq,
            )
            sender.sendto(pkt.pack(), ("127.0.0.1", port))
            time.sleep(0.01)
        t.join(timeout=2.0)
    finally:
        sender.close()
        sock.close()
        backend.close()

    assert len(received) == 3
    assert [s.seq for s in received] == [0, 1, 2]
    assert received[2].lx == 2000


def test_novarestrain_server_lifecycle() -> None:
    srv = NovaRestrainServer(host="127.0.0.1", port=0, dry_run=True, quiet=True)
    # Bind port 0 via start(), check metrics, and stop cleanly
    srv.start()
    try:
        metrics, _ = srv.get_snapshot()
        assert metrics.running is True
        assert metrics.connected is False
    finally:
        srv.stop()
    metrics_after, _ = srv.get_snapshot()
    assert metrics_after.running is False


if __name__ == "__main__":
    test_packet_layout_and_roundtrip()
    test_clamping_and_scaling()
    test_udp_loopback_with_dry_run_backend()
    test_novarestrain_server_lifecycle()
    print("All protocol and loopback tests passed.")
