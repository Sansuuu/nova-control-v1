"""Simulated controller test client for NovaRestrain pc-server."""

from __future__ import annotations

import argparse
import math
import socket
import time

from protocol import (
    DEFAULT_PORT,
    Button,
    ControllerMode,
    ControllerState,
    float_to_int16,
    float_to_uint8,
)


def send_frame(
    sock: socket.socket, target: tuple[str, int], state: ControllerState
) -> None:
    sock.sendto(state.pack(), target)
    state.seq = (state.seq + 1) & 0xFF


def run_simulation(host: str, port: int, mode: int, duration: float) -> None:
    target = (host, port)
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    state = ControllerState(mode=mode)

    print(
        f"[TestClient] Sending simulated {'PS5' if mode else 'Xbox 360'} inputs "
        f"to {host}:{port} for ~{duration:.1f}s at 60Hz..."
    )

    try:
        # 1. Circular sweep on Left Stick + opposing Right Stick + Trigger ramp
        steps = max(1, int(duration * 60 * 0.6))
        for i in range(steps):
            t = i / 60.0
            angle = 2.0 * math.pi * (i / max(1, steps))
            state.lx = float_to_int16(math.cos(angle))
            state.ly = float_to_int16(math.sin(angle))
            state.rx = float_to_int16(-math.cos(angle))
            state.ry = float_to_int16(math.sin(angle * 2))
            state.lt = float_to_uint8(0.5 + 0.5 * math.sin(angle))
            state.rt = float_to_uint8(0.5 - 0.5 * math.cos(angle))
            state.buttons = Button.A if (i // 15) % 2 == 0 else Button.B
            send_frame(sock, target, state)
            time.sleep(1.0 / 60.0)

        # 2. Cycle through face, shoulder, stick-click, system, and D-pad buttons
        sequence = [
            ("A / Cross", Button.A),
            ("B / Circle", Button.B),
            ("X / Square", Button.X),
            ("Y / Triangle", Button.Y),
            ("LB / L1", Button.LB),
            ("RB / R1", Button.RB),
            ("L3", Button.L3),
            ("R3", Button.R3),
            ("Start / Options", Button.START),
            ("Back / Share", Button.BACK),
            ("Guide / PS", Button.GUIDE),
            ("D-Pad Up", Button.DPAD_UP),
            ("D-Pad Up+Right", Button.DPAD_UP | Button.DPAD_RIGHT),
            ("D-Pad Right", Button.DPAD_RIGHT),
            ("D-Pad Down", Button.DPAD_DOWN),
            ("D-Pad Left", Button.DPAD_LEFT),
        ]
        state.lx = state.ly = state.rx = state.ry = 0
        state.lt = state.rt = 0
        hold_frames = max(4, int((duration * 0.4 * 60) / len(sequence)))
        for label, mask in sequence:
            print(f"[TestClient] Pressing {label} (0x{int(mask):04X})")
            state.buttons = int(mask)
            for _ in range(hold_frames):
                send_frame(sock, target, state)
                time.sleep(1.0 / 60.0)

        # 3. Neutral release frame
        state.buttons = 0
        state.lx = state.ly = state.rx = state.ry = 0
        state.lt = state.rt = 0
        send_frame(sock, target, state)
        print("[TestClient] Sent neutral reset packet. Done.")
    finally:
        sock.close()


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Simulate Android controller packets to NovaRestrain server"
    )
    parser.add_argument("--host", default="127.0.0.1", help="Server IP (default: 127.0.0.1)")
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help="UDP port (default: 5555)")
    parser.add_argument(
        "--mode",
        type=int,
        choices=[0, 1],
        default=ControllerMode.XBOX_360,
        help="0 = Xbox 360, 1 = PlayStation (default: 0)",
    )
    parser.add_argument(
        "--duration",
        type=float,
        default=4.0,
        help="Approximate test duration in seconds (default: 4.0)",
    )
    args = parser.parse_args()
    run_simulation(args.host, args.port, args.mode, args.duration)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
