# SPDX-FileCopyrightText: 2026 appstead
# SPDX-License-Identifier: AGPL-3.0-or-later
# The libraries ship their own keep rules. Add rules here only for a failure seen in a shrunk build.

# Keep file names and line numbers so a crash report from the shrunk build can be read.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
