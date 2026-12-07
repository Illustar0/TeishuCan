package com.illustar0.teishucan.platform

import dev.nucleusframework.core.runtime.Platform
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNull
import org.junit.Assume.assumeTrue

/** 读写本机登录钥匙串里的一条临时条目，只在 macOS 上运行；每个测试用独立的服务名，结束后删掉。 */
class MacKeychainItemTest {
    private val item = MacKeychainItem(service = "com.illustar0.teishucan.test.${UUID.randomUUID()}", account = "test")

    @BeforeTest
    fun requireMacOs() {
        assumeTrue("The login keychain exists only on macOS", Platform.Current == Platform.MacOS)
    }

    @AfterTest
    fun deleteItem() {
        if (Platform.Current == Platform.MacOS) item.delete()
    }

    @Test
    fun read_missingItem_returnsNull() {
        assertNull(item.read())
    }

    @Test
    fun write_missingItem_canBeReadBack() {
        item.write(byteArrayOf(0, 1, 2, -1))

        assertContentEquals(byteArrayOf(0, 1, 2, -1), item.read())
    }

    @Test
    fun write_existingItem_replacesContent() {
        item.write("old".encodeToByteArray())

        item.write("new".encodeToByteArray())

        assertContentEquals("new".encodeToByteArray(), item.read())
    }

    @Test
    fun delete_existingItem_removesIt() {
        item.write("value".encodeToByteArray())

        item.delete()

        assertNull(item.read())
    }

    @Test
    fun delete_missingItem_succeeds() {
        item.delete()

        assertNull(item.read())
    }
}
