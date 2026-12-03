package com.illustar0.teishucan.data

import okio.FileSystem
import okio.Path

internal val testSystemFileSystem: FileSystem = FileSystem.SYSTEM

internal val testSystemTempDir: Path = FileSystem.SYSTEM_TEMPORARY_DIRECTORY
