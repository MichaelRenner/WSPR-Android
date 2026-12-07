#!/usr/bin/env python3
"""Exercise PTT release against a local mock; never connects to a radio."""
import asyncio
import contextlib
import importlib.util
import pathlib
import unittest

spec = importlib.util.spec_from_file_location("guard", pathlib.Path(__file__).with_name("rigctld-guard.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)


class GuardTest(unittest.IsolatedAsyncioTestCase):
    async def asyncSetUp(self):
        self.ptt = 0
        async def backend(reader, writer):
            command = (await reader.readline()).decode().strip()
            if command.startswith("+\\set_ptt "):
                self.ptt = int(command[-1])
            reply = "get_ptt:\nPTT: %d\n" % self.ptt if command == "+\\get_ptt" else ""
            writer.write((reply + "RPRT 0\n").encode())
            await writer.drain()
            writer.close()
            await writer.wait_closed()
        self.backend = await asyncio.start_server(backend, "127.0.0.1", 0)
        self.guard = module.Guard("127.0.0.1", self.backend.sockets[0].getsockname()[1], idle=.2, max_tx=.5)
        self.proxy = await asyncio.start_server(self.guard.handle, "127.0.0.1", 0)
        self.watchdog = asyncio.create_task(self.guard.watchdog())
        self.reader, self.writer = await asyncio.open_connection("127.0.0.1", self.proxy.sockets[0].getsockname()[1])

    async def command(self, value):
        self.writer.write((value + "\n").encode()); await self.writer.drain()
        while True:
            line = await asyncio.wait_for(self.reader.readline(), 1)
            if not line or line.startswith(b"RPRT "):
                return line

    async def asyncTearDown(self):
        self.writer.close()
        # The maximum-duration test intentionally closes the peer while polling.
        with contextlib.suppress(ConnectionError):
            await self.writer.wait_closed()
        await asyncio.sleep(.05)
        self.watchdog.cancel()
        for server in [self.proxy, self.backend]:
            server.close(); await server.wait_closed()

    async def test_disconnect_releases(self):
        await self.command("+\\set_ptt 1"); self.assertEqual(self.ptt, 1)
        self.writer.close(); await self.writer.wait_closed()
        await asyncio.sleep(.1); self.assertEqual(self.ptt, 0)

    async def test_idle_lease_releases(self):
        await self.command("+\\set_ptt 1")
        await asyncio.sleep(.4); self.assertEqual(self.ptt, 0)

    async def test_maximum_even_with_keepalive(self):
        await self.command("+\\set_ptt 1")
        for _ in range(8):
            await asyncio.sleep(.08)
            if self.writer.is_closing(): break
            try: await self.command("+\\get_ptt")
            except (ConnectionError, BrokenPipeError): break
        self.assertEqual(self.ptt, 0)

    async def test_rejects_arbitrary_command(self):
        self.assertEqual(await self.command("+\\send_cmd TX1;"), b"RPRT -1\n")
        self.assertEqual(self.ptt, 0)


if __name__ == "__main__":
    unittest.main()
