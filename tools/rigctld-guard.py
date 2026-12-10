#!/usr/bin/env python3
"""Single-client Hamlib proxy with an independent PTT lease. Python 3.9+, no packages."""
import argparse
import asyncio
import contextlib
import re
import time


class Guard:
    def __init__(self, backend_host, backend_port, idle=3.0, max_tx=115.0):
        self.backend = (backend_host, backend_port)
        self.idle, self.max_tx = idle, max_tx
        self.lock = asyncio.Lock()
        self.client = None
        self.held = False
        self.started = self.last = 0.0

    async def forward(self, command):
        reader, writer = await asyncio.wait_for(asyncio.open_connection(*self.backend, limit=2048), 1)
        try:
            writer.write(command + b"\n")
            await writer.drain()
            response = bytearray()
            for _ in range(24):
                line = await asyncio.wait_for(reader.readline(), 1)
                if not line or len(line) > 1024:
                    raise OSError("Incomplete backend reply")
                response.extend(line)
                if line.startswith(b"RPRT "):
                    return bytes(response)
            raise OSError("Backend reply too long")
        finally:
            writer.close()
            with contextlib.suppress(Exception):
                await writer.wait_closed()

    async def release(self):
        if not self.held:
            return
        for _ in range(2):
            try:
                result = await self.forward(b"+\\set_ptt 0")
                state = await self.forward(b"+\\get_ptt")
                if result.endswith(b"RPRT 0\n") and b"PTT: 0\n" in state:
                    self.held = False
                    return
            except Exception:
                pass
        print("WARNING: PTT OFF unconfirmed; check radio/backend", flush=True)

    async def watchdog(self):
        while True:
            await asyncio.sleep(0.1)
            if self.held and (time.monotonic() - self.last > self.idle or
                              time.monotonic() - self.started > self.max_tx):
                async with self.lock:
                    if self.client:
                        self.client.close()
                    await self.release()

    async def handle(self, reader, writer):
        if self.client is not None or self.held:
            writer.close()
            return
        self.client = writer
        self.last = time.monotonic()
        try:
            while not writer.is_closing():
                line = await asyncio.wait_for(reader.readline(), self.idle)
                if not line:
                    break
                command = line.strip()
                # Only the extended protocol used by this app. No arbitrary rig commands.
                words = command.split()
                if not words:
                    break
                verb = words[0]
                allowed = (len(words) == 1 and verb in (b"+\\get_freq", b"+\\get_ptt", b"+\\get_split_vfo")) or (
                    len(words) == 2 and verb == b"+\\set_freq" and words[1].isdigit()) or (
                    len(words) == 2 and verb == b"+\\set_ptt" and words[1] in (b"0", b"1")) or command == b"+\\set_split_vfo 0 VFOA"
                number = rb"(?:0(?:\.[0-9]+)?|1(?:\.0+)?)(?:[eE][-+]?[0-9]+)?"
                power_set = re.fullmatch(rb"\+\\set_level RFPOWER " + number, command) is not None
                if power_set:
                    allowed = 0.0 <= float(words[2]) <= 1.0 and not self.held
                allowed = allowed or command in (b"+\\get_mode", b"+\\set_mode USB 0", b"+\\get_level RFPOWER")
                if re.fullmatch(rb"\+\\power2mW " + number + rb" [0-9]{5,11} [A-Z0-9_-]{1,16}", command):
                    allowed = 0.0 <= float(words[1]) <= 1.0
                if re.fullmatch(rb"\+\\mW2power [0-9]{1,7} [0-9]{5,11} [A-Z0-9_-]{1,16}", command):
                    allowed = 1 <= int(words[1]) <= 1000000
                if not allowed or len(command) > 100:
                    writer.write(b"RPRT -1\n")
                    await writer.drain()
                    continue
                async with self.lock:
                    self.last = time.monotonic()
                    if command == b"+\\set_ptt 1":
                        if self.held:
                            raise OSError("PTT already held")
                        state = await self.forward(b"+\\get_ptt")
                        if b"PTT: 0\n" not in state:
                            raise OSError("Radio not in RX")
                        self.held = True
                        self.started = time.monotonic()
                    if power_set:
                        state = await self.forward(b"+\\get_ptt")
                        if self.held or b"PTT: 0\n" not in state:
                            writer.write(b"RPRT -1\n")
                            await writer.drain()
                            continue
                    result = await self.forward(command)
                    if command == b"+\\set_ptt 0" and result.endswith(b"RPRT 0\n"):
                        state = await self.forward(b"+\\get_ptt")
                        if b"PTT: 0\n" in state:
                            self.held = False
                    writer.write(result)
                    await writer.drain()
        except Exception as error:
            print(f"Client ended: {error}", flush=True)
        finally:
            async with self.lock:
                await self.release()
            writer.close()
            with contextlib.suppress(Exception):
                await writer.wait_closed()
            self.client = None


async def run(args):
    guard = Guard(args.backend_host, args.backend_port)
    server = await asyncio.start_server(guard.handle, args.listen, args.port, limit=2048)
    watchdog = asyncio.create_task(guard.watchdog())
    print(f"Listening on {args.listen}:{args.port}; backend {args.backend_host}:{args.backend_port}", flush=True)
    try:
        async with server:
            await server.serve_forever()
    finally:
        watchdog.cancel()
        if guard.client:
            guard.client.close()
        async with guard.lock:
            await guard.release()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--listen", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=4534)
    parser.add_argument("--backend-host", default="127.0.0.1")
    parser.add_argument("--backend-port", type=int, default=4532)
    try:
        asyncio.run(run(parser.parse_args()))
    except KeyboardInterrupt:
        pass
