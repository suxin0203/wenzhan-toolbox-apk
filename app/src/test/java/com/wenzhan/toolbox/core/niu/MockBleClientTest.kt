package com.wenzhan.toolbox.core.niu

import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 模拟车机全流程场景测试:扫描过滤 → 连接状态机 → 发帧收ACK → 故障注入。 */
class MockBleClientTest {

    @Test
    fun 扫描按名称前缀过滤命中() = runTest {
        val client = MockBleClient(MockScenario(scanIntervalMs = 100))
        val found = mutableListOf<BleDevice>()
        val job = launch { client.scan("NIU").collect { found.add(it) } }
        advanceTimeBy(1000)
        assertTrue(found.isNotEmpty())
        assertEquals("NIU Link 82D6", found.first().name)
        job.cancel()
    }

    @Test
    fun 扫描前缀不匹配则无结果() = runTest {
        val client = MockBleClient(MockScenario(scanIntervalMs = 100))
        val found = mutableListOf<BleDevice>()
        val job = launch { client.scan("XIAOMI").collect { found.add(it) } }
        advanceTimeBy(1000)
        assertTrue(found.isEmpty())
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun 全量扫描含干扰设备_经识别器过滤后只剩小牛() = runTest {
        val client = MockBleClient(MockScenario(scanIntervalMs = 100))
        val niuOnly = mutableListOf<String>()
        val job = launch {
            client.scan(null).collect { d ->
                if (NiuDeviceFilter.isNiuVehicle(d.name) && d.name !in niuOnly) niuOnly.add(d.name!!)
            }
        }
        advanceTimeBy(2000)
        // 两台小牛都在,干扰设备(midea/米家秤)被排除
        assertEquals(setOf("NIU Link 82D6", "NIU Link+ E230"), niuOnly.toSet())
        job.cancel()
        coroutineContext.cancelChildren()
    }

    @Test
    fun 连接状态机完整走一遍() = runTest {
        val client = MockBleClient()
        val states = mutableListOf<BleConnState>()
        backgroundScope.launch { client.state.collect { states.add(it) } }
        val ok = async { client.connect(BleDevice("AA:BB:CC:0D:88:66", "NIU-CMU-8866")) }
        advanceTimeBy(2000)
        assertTrue(ok.await())
        assertEquals(
            listOf(
                BleConnState.DISCONNECTED,
                BleConnState.CONNECTING,
                BleConnState.CONNECTED,
                BleConnState.SERVICE_DISCOVERED,
            ),
            states,
        )
    }

    @Test
    fun 未连接时写入直接失败() = runTest {
        val client = MockBleClient()
        val frame = NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V48)
        val r = client.write(frame)
        assertTrue(r.isFailure)
    }

    @Test
    fun 连接后发送48V帧收到成功ACK并更新模拟档位() = runTest {
        val client = MockBleClient()
        val acks = mutableListOf<ByteArray>()
        backgroundScope.launch { client.incoming.collect { acks.add(it) } }
        val connected = async { client.connect(BleDevice("AA:BB:CC:0D:88:66", "NIU-CMU-8866")) }
        advanceTimeBy(2000)
        assertTrue(connected.await())

        val frame = NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V48)
        val r = async { client.write(frame) }
        advanceTimeBy(500)

        assertTrue(r.await().isSuccess)
        assertEquals(1, acks.size)
        assertEquals("43 54 55 3B 0B 0C 06 01", HexCodec.toHex(acks.first()))
        assertEquals(VoltageLevel.V48, client.simulatedVoltage.value)
    }

    @Test
    fun 发送非法帧收到失败ACK且档位不变() = runTest {
        val client = MockBleClient()
        val acks = mutableListOf<ByteArray>()
        backgroundScope.launch { client.incoming.collect { acks.add(it) } }
        val connected = async { client.connect(BleDevice("AA:BB:CC:0D:88:66", "NIU-CMU-8866")) }
        advanceTimeBy(2000)
        assertTrue(connected.await())

        val w = async { client.write("0001020304".let(HexCodec::fromHex)) }
        advanceTimeBy(500)
        assertTrue(w.await().isSuccess)
        assertEquals("43 54 55 3B 0B 0C 06 00", HexCodec.toHex(acks.first()))
        assertNull(client.simulatedVoltage.value)
    }

    @Test
    fun 注入连接失败返回false并抛Error事件() = runTest {
        val client = MockBleClient(MockScenario(failConnect = true))
        val events = mutableListOf<BleEvent>()
        backgroundScope.launch { client.events.collect { events.add(it) } }
        val ok = async { client.connect(BleDevice("AA:BB:CC:0D:88:66", "NIU-CMU-8866")) }
        advanceTimeBy(2000)
        assertFalse(ok.await())
        assertEquals(BleConnState.DISCONNECTED, client.state.value)
        assertTrue(events.first() is BleEvent.Error)
    }

    @Test
    fun 连接中途断开_不会卡在已连接状态() = runTest {
        val client = MockBleClient()
        val connected = async { client.connect(BleDevice("54:88:FE:35:82:D6", "NIU Link 82D6")) }
        advanceTimeBy(500) // 连接进行中(CONNECTED→发现服务之间)
        val off = async { client.disconnect() }
        advanceTimeBy(2000)
        assertFalse(connected.await()) // 连接流程被断开打断,不得返回 true
        off.await() // 断开流程正常完成
        assertEquals(BleConnState.DISCONNECTED, client.state.value)
    }

    @Test
    fun 运行时注入连接失败旋钮生效() = runTest {
        val client = MockBleClient()
        client.injectConnectFail = true
        val ok = async { client.connect(BleDevice("54:88:FE:35:82:D6", "NIU Link 82D6")) }
        advanceTimeBy(2000)
        assertFalse(ok.await())
        assertEquals(BleConnState.DISCONNECTED, client.state.value)
    }

    @Test
    fun 运行时注入写入失败旋钮生效() = runTest {
        val client = MockBleClient()
        client.injectWriteFail = true
        val connected = async { client.connect(BleDevice("54:88:FE:35:82:D6", "NIU Link 82D6")) }
        advanceTimeBy(2000)
        assertTrue(connected.await())
        val w = async { client.write(NiuFrames.buildSetVoltage(NiuProtocolFamily.UART_SINGLE_WIRE, VoltageLevel.V60)) }
        advanceTimeBy(500)
        assertTrue(w.await().isFailure)
    }

    @Test
    fun 断开后回到未连接并抛Disconnected事件() = runTest {
        val client = MockBleClient()
        val events = mutableListOf<BleEvent>()
        backgroundScope.launch { client.events.collect { events.add(it) } }
        val connected = async { client.connect(BleDevice("AA:BB:CC:0D:88:66", "NIU-CMU-8866")) }
        advanceTimeBy(2000)
        assertTrue(connected.await())

        val done = async { client.disconnect() }
        advanceTimeBy(500)
        assertTrue(done.isCompleted)

        assertEquals(BleConnState.DISCONNECTED, client.state.value)
        assertTrue(events.contains(BleEvent.Disconnected))
    }
}
