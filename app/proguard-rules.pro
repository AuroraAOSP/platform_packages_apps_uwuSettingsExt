# SPDX-FileCopyrightText: The uwuAOSP Project
# SPDX-License-Identifier: Apache-2.0

# Gradle compiles against the matching ROM's full framework.jar. Its framework
# implementation references boot-classpath APIs absent from the public Android
# SDK. Android provides these at runtime; never package replacement stubs in the APK.
# Keep this list exact so genuinely missing application dependencies still fail R8.
-dontwarn android.provider.DeviceConfig$OnPropertiesChangedListener
-dontwarn android.provider.DeviceConfig$Properties
-dontwarn dalvik.system.BlockGuard$VmPolicy
-dontwarn dalvik.system.CloseGuard
-dontwarn libcore.util.NativeAllocationRegistry
-dontwarn sun.misc.Cleaner

# Optional nullability metadata referenced by Okio, not executable application code.
-dontwarn javax.annotation.Nullable
