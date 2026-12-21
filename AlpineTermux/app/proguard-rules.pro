# Keep the terminal emulation library intact: it is driven through JNI
# and its classes are looked up by the native layer.
-keep class com.termux.terminal.** { *; }
-keep class com.termux.view.** { *; }

# commons-compress uses service loaders for compressor factories.
-keep class org.apache.commons.compress.compressors.** { *; }
