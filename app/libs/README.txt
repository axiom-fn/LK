Place the classic Xposed API jar here as:  api-82.jar

Where to get it (any one):
  - From the LSPosed/Xposed ecosystem: XposedBridgeApi-82.jar (widely mirrored).
  - Or build against libxposed modern API instead (see README "Using the modern API").

The jar is compileOnly — it is NOT packaged into the APK; LSPosed provides the
real implementation at runtime. Without it the project will not compile.
