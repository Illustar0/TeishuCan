package com.illustar0.teishucan.data

import okio.FileSystem
import okio.Path

internal expect val testSystemFileSystem: FileSystem

internal expect val testSystemTempDir: Path
