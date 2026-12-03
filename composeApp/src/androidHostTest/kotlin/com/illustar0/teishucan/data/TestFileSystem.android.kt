package com.illustar0.teishucan.data

import okio.FileSystem
import okio.Path

internal actual val testSystemFileSystem: FileSystem = FileSystem.SYSTEM

internal actual val testSystemTempDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY
