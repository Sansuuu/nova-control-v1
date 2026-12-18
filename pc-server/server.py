"""Low-latency UDP/TCP virtual gamepad receiver for Windows (ViGEmBus) and Linux (uinput)."""

from __future__ import annotations

import argparse
import platform
import socket
import sys
import threading
import time
from dataclasses import dataclass
from typing import Callable, Protocol

from protocol import (
    DEFAULT_PORT,
    PACKET_SIZE,
    Button,
    ControllerMode,
    ControllerState,
)

DISCOVER_REQUEST = b"NOVARESTRAIN_DISCOVER"
ACK_PACKET = b"NRK1"


class VirtualGamepadBackend(Protocol):
    def apply(self, state: ControllerState) -> None: ...
    def close(self) -> None: ...


@dataclass(slots=True)
class ServerMetrics:
    running: bool = False
    connected: bool = False
    mode: int = ControllerMode.XBOX_360
    packets_per_sec: float = 0.0
    transport_label: str = "Waiting for Wi-Fi or USB"
    pc_name: str = ""
    os_name: str = ""
    error: str | None = None


def build_discover_response() -> bytes:
    hostname = socket.gethostname() or "PC"
    os_name = platform.system() or "PC"
    return f"NOVARESTRAIN_HERE|{hostname}|{os_name}".encode("utf-8")


class WindowsVGamepadBackend:
    """Virtual Xbox 360 and DualShock 4 backend using vgamepad (ViGEmBus)."""

    def __init__(self, initial_mode: int = ControllerMode.XBOX_360) -> None:
        try:
            import vgamepad as vg  # type: ignore[import-not-found]
        except ImportError as exc:
            raise RuntimeError(
                "vgamepad is not installed. Run: pip install -r requirements.txt"
            ) from exc
        except Exception as exc:
            raise RuntimeError(
                f"Failed to initialize ViGEmBus driver ({exc}). "
                "Ensure ViGEmBus is installed on Windows."
            ) from exc

        self._vg = vg
        self._mode: int | None = None
        self._pad = None
        self._xbox_map = [
            (Button.A, vg.XUSB_BUTTON.XUSB_GAMEPAD_A),
            (Button.B, vg.XUSB_BUTTON.XUSB_GAMEPAD_B),
            (Button.X, vg.XUSB_BUTTON.XUSB_GAMEPAD_X),
            (Button.Y, vg.XUSB_BUTTON.XUSB_GAMEPAD_Y),
            (Button.LB, vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER),
            (Button.RB, vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER),
            (Button.L3, vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_THUMB),
            (Button.R3, vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_THUMB),
            (Button.START, vg.XUSB_BUTTON.XUSB_GAMEPAD_START),
            (Button.BACK, vg.XUSB_BUTTON.XUSB_GAMEPAD_BACK),
            (Button.GUIDE, vg.XUSB_BUTTON.XUSB_GAMEPAD_GUIDE),
            (Button.DPAD_UP, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_UP),
            (Button.DPAD_DOWN, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_DOWN),
            (Button.DPAD_LEFT, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_LEFT),
            (Button.DPAD_RIGHT, vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_RIGHT),
        ]
        self._ds4_map = [
            (Button.A, vg.DS4_BUTTONS.DS4_BUTTON_CROSS),
            (Button.B, vg.DS4_BUTTONS.DS4_BUTTON_CIRCLE),
            (Button.X, vg.DS4_BUTTONS.DS4_BUTTON_SQUARE),
            (Button.Y, vg.DS4_BUTTONS.DS4_BUTTON_TRIANGLE),
            (Button.LB, vg.DS4_BUTTONS.DS4_BUTTON_SHOULDER_LEFT),
            (Button.RB, vg.DS4_BUTTONS.DS4_BUTTON_SHOULDER_RIGHT),
            (Button.L3, vg.DS4_BUTTONS.DS4_BUTTON_THUMB_LEFT),
            (Button.R3, vg.DS4_BUTTONS.DS4_BUTTON_THUMB_RIGHT),
            (Button.START, vg.DS4_BUTTONS.DS4_BUTTON_OPTIONS),
            (Button.BACK, vg.DS4_BUTTONS.DS4_BUTTON_SHARE),
        ]
        self._ensure_mode(initial_mode)

    def _ensure_mode(self, mode: int) -> None:
        normalized = (
            ControllerMode.PLAYSTATION
            if mode == ControllerMode.PLAYSTATION
            else ControllerMode.XBOX_360
        )
        if self._mode == normalized and self._pad is not None:
            return
        self.close()
        try:
            if normalized == ControllerMode.PLAYSTATION:
                self._pad = self._vg.VDS4Gamepad()
                print("[Backend] Active virtual device: DualShock 4 (ViGEmBus)")
            else:
                self._pad = self._vg.VX360Gamepad()
                print("[Backend] Active virtual device: Xbox 360 (ViGEmBus)")
        except Exception as exc:
            raise RuntimeError(
                f"Could not create virtual controller ({exc}). "
                "Is the ViGEmBus driver installed?"
            ) from exc
        self._mode = normalized

    @staticmethod
    def _int16_to_float(val: int) -> float:
        return val / 32767.0 if val >= 0 else val / 32768.0

    def _ds4_dpad(self, buttons: int):
        d = self._vg.DS4_DPAD_DIRECTIONS
        up = bool(buttons & Button.DPAD_UP)
        down = bool(buttons & Button.DPAD_DOWN)
        left = bool(buttons & Button.DPAD_LEFT)
        right = bool(buttons & Button.DPAD_RIGHT)
        if up and not down:
            if left and not right:
                return d.DS4_BUTTON_DPAD_NORTHWEST
            if right and not left:
                return d.DS4_BUTTON_DPAD_NORTHEAST
            return d.DS4_BUTTON_DPAD_NORTH
        if down and not up:
            if left and not right:
                return d.DS4_BUTTON_DPAD_SOUTHWEST
            if right and not left:
                return d.DS4_BUTTON_DPAD_SOUTHEAST
            return d.DS4_BUTTON_DPAD_SOUTH
        if left and not right:
            return d.DS4_BUTTON_DPAD_WEST
        if right and not left:
            return d.DS4_BUTTON_DPAD_EAST
        return d.DS4_BUTTON_DPAD_NONE

    def apply(self, state: ControllerState) -> None:
        self._ensure_mode(state.mode)
        pad = self._pad
        assert pad is not None

        if self._mode == ControllerMode.XBOX_360:
            for bit, btn in self._xbox_map:
                if state.buttons & bit:
                    pad.press_button(button=btn)
                else:
                    pad.release_button(button=btn)
            pad.left_joystick(x_value=state.lx, y_value=state.ly)
            pad.right_joystick(x_value=state.rx, y_value=state.ry)
            pad.left_trigger(value=state.lt)
            pad.right_trigger(value=state.rt)
        else:
            for bit, btn in self._ds4_map:
                if state.buttons & bit:
                    pad.press_button(button=btn)
                else:
                    pad.release_button(button=btn)

            if state.buttons & Button.GUIDE:
                pad.press_special_button(
                    special_button=self._vg.DS4_SPECIAL_BUTTONS.DS4_SPECIAL_BUTTON_PS
                )
            else:
                pad.release_special_button(
                    special_button=self._vg.DS4_SPECIAL_BUTTONS.DS4_SPECIAL_BUTTON_PS
                )

            if state.lt > 0:
                pad.press_button(button=self._vg.DS4_BUTTONS.DS4_BUTTON_TRIGGER_LEFT)
            else:
                pad.release_button(button=self._vg.DS4_BUTTONS.DS4_BUTTON_TRIGGER_LEFT)

            if state.rt > 0:
                pad.press_button(button=self._vg.DS4_BUTTONS.DS4_BUTTON_TRIGGER_RIGHT)
            else:
                pad.release_button(button=self._vg.DS4_BUTTONS.DS4_BUTTON_TRIGGER_RIGHT)

            pad.directional_pad(direction=self._ds4_dpad(state.buttons))
            pad.left_joystick_float(
                x_value_float=self._int16_to_float(state.lx),
                y_value_float=self._int16_to_float(state.ly),
            )
            pad.right_joystick_float(
                x_value_float=self._int16_to_float(state.rx),
                y_value_float=self._int16_to_float(state.ry),
            )
            pad.left_trigger(value=state.lt)
            pad.right_trigger(value=state.rt)

        pad.update()

    def close(self) -> None:
        if self._pad is not None:
            try:
                self._pad.reset()
                self._pad.update()
            except Exception:
                pass
            self._pad = None
            self._mode = None


class LinuxEvdevBackend:
    """Virtual gamepad backend on Linux using python-evdev UInput."""

    def __init__(self, initial_mode: int = ControllerMode.XBOX_360) -> None:
        try:
            from evdev import AbsInfo, UInput, ecodes as e  # type: ignore[import-not-found]
        except ImportError as exc:
            raise RuntimeError(
                "evdev is not installed. Run: pip install -r requirements.txt"
            ) from exc

        self._UInput = UInput
        self._AbsInfo = AbsInfo
        self._e = e
        self._mode: int | None = None
        self._ui = None
        self._btn_map = [
            (Button.A, e.BTN_SOUTH),
            (Button.B, e.BTN_EAST),
            (Button.X, e.BTN_WEST),
            (Button.Y, e.BTN_NORTH),
            (Button.LB, e.BTN_TL),
            (Button.RB, e.BTN_TR),
            (Button.L3, e.BTN_THUMBL),
            (Button.R3, e.BTN_THUMBR),
            (Button.START, e.BTN_START),
            (Button.BACK, e.BTN_SELECT),
            (Button.GUIDE, e.BTN_MODE),
        ]
        self._ensure_mode(initial_mode)

    def _ensure_mode(self, mode: int) -> None:
        normalized = (
            ControllerMode.PLAYSTATION
            if mode == ControllerMode.PLAYSTATION
            else ControllerMode.XBOX_360
        )
        if self._mode == normalized and self._ui is not None:
            return
        self.close()
        e = self._e
        stick_info = self._AbsInfo(
            value=0, min=-32768, max=32767, fuzz=16, flat=128, resolution=0
        )
        trigger_info = self._AbsInfo(
            value=0, min=0, max=255, fuzz=0, flat=0, resolution=0
        )
        hat_info = self._AbsInfo(
            value=0, min=-1, max=1, fuzz=0, flat=0, resolution=0
        )
        cap = {
            e.EV_KEY: [code for _, code in self._btn_map],
            e.EV_ABS: [
                (e.ABS_X, stick_info),
                (e.ABS_Y, stick_info),
                (e.ABS_RX, stick_info),
                (e.ABS_RY, stick_info),
                (e.ABS_Z, trigger_info),
                (e.ABS_RZ, trigger_info),
                (e.ABS_HAT0X, hat_info),
                (e.ABS_HAT0Y, hat_info),
            ],
        }
        if normalized == ControllerMode.PLAYSTATION:
            name = "NovaRestrain Virtual DualSense"
            vendor, product = 0x054C, 0x0CE6
        else:
            name = "NovaRestrain Virtual Xbox 360"
            vendor, product = 0x045E, 0x028E

        try:
            self._ui = self._UInput(
                cap, name=name, vendor=vendor, product=product, version=0x0110
            )
            print(f"[Backend] Active virtual device: {name} (uinput)")
        except PermissionError as exc:
            raise RuntimeError(
                "Permission denied opening /dev/uinput. "
                "Add your user to the 'input' group or configure udev rules."
            ) from exc
        self._mode = normalized

    @staticmethod
    def _invert_y(val: int) -> int:
        if val == -32768:
            return 32767
        return -val

    def apply(self, state: ControllerState) -> None:
        self._ensure_mode(state.mode)
        ui = self._ui
        assert ui is not None
        e = self._e

        for bit, code in self._btn_map:
            ui.write(e.EV_KEY, code, 1 if (state.buttons & bit) else 0)

        hat_x = (-1 if (state.buttons & Button.DPAD_LEFT) else 0) + (
            1 if (state.buttons & Button.DPAD_RIGHT) else 0
        )
        hat_y = (-1 if (state.buttons & Button.DPAD_UP) else 0) + (
            1 if (state.buttons & Button.DPAD_DOWN) else 0
        )

        ui.write(e.EV_ABS, e.ABS_X, state.lx)
        ui.write(e.EV_ABS, e.ABS_Y, self._invert_y(state.ly))
        ui.write(e.EV_ABS, e.ABS_RX, state.rx)
        ui.write(e.EV_ABS, e.ABS_RY, self._invert_y(state.ry))
        ui.write(e.EV_ABS, e.ABS_Z, state.lt)
        ui.write(e.EV_ABS, e.ABS_RZ, state.rt)
        ui.write(e.EV_ABS, e.ABS_HAT0X, hat_x)
        ui.write(e.EV_ABS, e.ABS_HAT0Y, hat_y)
        ui.syn()

    def close(self) -> None:
        if self._ui is not None:
            try:
                self._ui.close()
            except Exception:
                pass
            self._ui = None
            self._mode = None


class DryRunBackend:
    """Logs decoded packets without touching OS virtual gamepad drivers."""

    def __init__(self) -> None:
        self._last_log = 0.0

    def apply(self, state: ControllerState) -> None:
        now = time.monotonic()
        if now - self._last_log >= 0.25 or state.buttons:
            mode_str = "PS5/DS4" if state.mode == ControllerMode.PLAYSTATION else "Xbox360"
            print(
                f"[DryRun] mode={mode_str} seq={state.seq:3d} "
                f"btns=0x{state.buttons:04X} "
                f"L=({state.lx:6d},{state.ly:6d}) "
                f"R=({state.rx:6d},{state.ry:6d}) "
                f"LT={state.lt:3d} RT={state.rt:3d}"
            )
            self._last_log = now

    def close(self) -> None:
        pass


def create_backend(dry_run: bool = False) -> VirtualGamepadBackend:
    if dry_run:
        print("[Backend] Dry-run mode enabled (no virtual device created)")
        return DryRunBackend()

    system = platform.system()
    if system == "Windows":
        return WindowsVGamepadBackend()
    if system == "Linux":
        return LinuxEvdevBackend()
    raise RuntimeError(f"Unsupported operating system: {system}")


class NovaRestrainServer:
    """Thread-safe controller receiver driving both CLI and Windows GUI app."""

    def __init__(
        self,
        host: str = "0.0.0.0",
        port: int = DEFAULT_PORT,
        dry_run: bool = False,
        quiet: bool = False,
        on_log: Callable[[str], None] | None = None,
    ) -> None:
        self.host = host
        self.port = port
        self.dry_run = dry_run
        self.quiet = quiet
        self._on_log = on_log

        self._stop_event = threading.Event()
        self._state_lock = threading.Lock()
        self._backend_lock = threading.Lock()
        self._thread: threading.Thread | None = None

        self._backend: VirtualGamepadBackend | None = None
        self._udp_sock: socket.socket | None = None

        self._last_state = ControllerState()
        self._last_packet_time = 0.0
        self._window_packet_count = 0
        self._window_start = time.monotonic()
        self._current_rate = 0.0
        self._transport_label = "Waiting for Wi-Fi or USB"
        self._error: str | None = None

    def _log(self, msg: str) -> None:
        if self._on_log is not None:
            self._on_log(msg)
        else:
            print(msg)

    def get_snapshot(self) -> tuple[ServerMetrics, ControllerState]:
        with self._state_lock:
            now = time.monotonic()
            connected = (
                not self._stop_event.is_set()
                and self._thread is not None
                and self._thread.is_alive()
                and (now - self._last_packet_time) < 2.0
            )
            metrics = ServerMetrics(
                running=self._thread is not None and self._thread.is_alive(),
                connected=connected,
                mode=self._last_state.mode,
                packets_per_sec=self._current_rate if connected else 0.0,
                transport_label=self._transport_label if connected else "Waiting for Wi-Fi or USB",
                pc_name=socket.gethostname() or "PC",
                os_name=f"{platform.system()} {platform.release()}",
                error=self._error,
            )
            state_copy = ControllerState(
                mode=self._last_state.mode,
                buttons=self._last_state.buttons,
                lx=self._last_state.lx,
                ly=self._last_state.ly,
                rx=self._last_state.rx,
                ry=self._last_state.ry,
                lt=self._last_state.lt,
                rt=self._last_state.rt,
                seq=self._last_state.seq,
            )
            return metrics, state_copy

    def _apply_packet(self, state: ControllerState, transport: str) -> None:
        assert self._backend is not None
        with self._backend_lock:
            self._backend.apply(state)
        now = time.monotonic()
        with self._state_lock:
            self._last_state = state
            self._last_packet_time = now
            self._transport_label = transport
            self._window_packet_count += 1
            elapsed = now - self._window_start
            if elapsed >= 1.0:
                self._current_rate = self._window_packet_count / elapsed
                self._window_packet_count = 0
                self._window_start = now

    def start(self) -> None:
        if self._thread is not None and self._thread.is_alive():
            return

        self._stop_event.clear()
        self._error = None

        try:
            backend = create_backend(dry_run=self.dry_run)
            udp_sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
            udp_sock.setsockopt(socket.SOL_SOCKET, socket.SO_BROADCAST, 1)
            udp_sock.bind((self.host, self.port))
            udp_sock.settimeout(0.4)
        except Exception as exc:
            self._error = str(exc)
            raise

        self._backend = backend
        self._udp_sock = udp_sock

        self._thread = threading.Thread(target=self._run_loop, daemon=True)
        self._thread.start()

    def _run_loop(self) -> None:
        assert self._udp_sock is not None
        assert self._backend is not None

        discover_reply = build_discover_response()
        active_mode: int | None = None
        packet_count = 0
        last_stats = time.monotonic()

        try:
            while not self._stop_event.is_set():
                try:
                    data, addr = self._udp_sock.recvfrom(1024)
                except socket.timeout:
                    continue
                except OSError:
                    break

                if data == DISCOVER_REQUEST:
                    try:
                        self._udp_sock.sendto(discover_reply, addr)
                    except OSError:
                        pass
                    if not self.quiet:
                        self._log("[Discover] Responded to discovery probe")
                    continue

                if len(data) != PACKET_SIZE:
                    if not self.quiet:
                        self._log(
                            f"[Warn] Ignored {len(data)}-byte packet (expected {PACKET_SIZE})"
                        )
                    continue

                state = ControllerState.unpack(data)
                self._apply_packet(state, "Wi-Fi / USB")
                packet_count += 1

                is_new_session = active_mode != state.mode
                if is_new_session:
                    active_mode = state.mode
                    mode_label = (
                        "PlayStation"
                        if state.mode == ControllerMode.PLAYSTATION
                        else "Xbox 360"
                    )
                    self._log(f"[Connect] Controller stream active (mode={mode_label})")

                if is_new_session or (packet_count % 30 == 0):
                    try:
                        self._udp_sock.sendto(ACK_PACKET, addr)
                    except OSError:
                        pass

                now = time.monotonic()
                if not self.quiet and now - last_stats >= 5.0:
                    rate = packet_count / (now - last_stats)
                    self._log(f"[Stats] {rate:.1f} pkt/s | last seq={state.seq}")
                    packet_count = 0
                    last_stats = now
        finally:
            self._cleanup()

    def _cleanup(self) -> None:
        if self._udp_sock is not None:
            try:
                self._udp_sock.close()
            except OSError:
                pass
            self._udp_sock = None
        if self._backend is not None:
            self._backend.close()
            self._backend = None

    def stop(self) -> None:
        self._stop_event.set()
        if self._udp_sock is not None:
            try:
                self._udp_sock.close()
            except OSError:
                pass
        if self._thread is not None:
            self._thread.join(timeout=2.0)
            self._thread = None


def run_server(host: str, port: int, dry_run: bool = False, quiet: bool = False) -> None:
    server = NovaRestrainServer(host=host, port=port, dry_run=dry_run, quiet=quiet)
    server.start()
    print("=" * 60)
    print("  NovaRestrain Virtual Gamepad Server")
    print("=" * 60)
    print(f"  OS Detected : {platform.system()} ({platform.release()})")
    print(f"  PC Name     : {socket.gethostname()}")
    print("  Status      : Ready for Wi-Fi and USB auto-discovery")
    print("  Press Ctrl+C to stop.")
    print("=" * 60)
    try:
        while True:
            time.sleep(0.5)
    except KeyboardInterrupt:
        print("\n[Server] Shutting down...")
    finally:
        server.stop()


def main() -> int:
    parser = argparse.ArgumentParser(
        description="NovaRestrain low-latency virtual gamepad receiver"
    )
    parser.add_argument("--host", default="0.0.0.0", help=argparse.SUPPRESS)
    parser.add_argument("--port", type=int, default=DEFAULT_PORT, help=argparse.SUPPRESS)
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Log decoded packets without creating a virtual OS controller",
    )
    parser.add_argument(
        "--quiet", action="store_true", help="Suppress periodic rate statistics"
    )
    args = parser.parse_args()

    try:
        run_server(args.host, args.port, dry_run=args.dry_run, quiet=args.quiet)
    except RuntimeError as exc:
        print(f"[Error] {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
