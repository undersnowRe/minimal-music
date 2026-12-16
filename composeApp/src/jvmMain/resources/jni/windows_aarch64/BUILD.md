Rebuild from git clone --recursive --branch v1.0.18 https://github.com/dokar3/quickjs-kt.git
in quickjs-kt/quickjs/native with MSYS2 CLANGARM64 and an ARM64 JDK 21.
Adjust the JDK path as needed. Copy libquickjs.dll to this directory.

```powershell
$env:Path="C:/msys64/clangarm64/bin;"+$env:Path
$jdk="$env:USERPROFILE/.gradle/jdks/microsoft-21-aarch64-windows.2"
$v=(Get-Content quickjs/VERSION).Trim()
$src=Get-ChildItem jni -Recurse -Filter '*.c' | Select-Object -ExpandProperty FullName
clang -shared -O2 -static -DCONFIG_WIN32 -DCONFIG_BIGNUM "-DCONFIG_VERSION=`"$v`"" -Iquickjs -Icommon -Ic-vector -Ijni -Ijni/mapping "-I$jdk/include" "-I$jdk/include/win32" quickjs/cutils.c quickjs/dtoa.c quickjs/libregexp.c quickjs/libunicode.c quickjs/quickjs.c common/quickjs_version.c common/quickjs_interrupt.c @src -lpthread -o libquickjs.dll 2>&1 | Select-Object -Last 12
```
