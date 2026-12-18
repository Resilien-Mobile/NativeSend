# Netty 4.2.22 的 TypeParameterMatcher 按泛型参数名反射基类与继承链。
# 只保留实际使用这种反射的类型层级，仍允许删除未使用类及重命名。
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep,allowshrinking,allowobfuscation class io.netty.resolver.AbstractAddressResolver
-keep,allowshrinking,allowobfuscation class * extends io.netty.resolver.AbstractAddressResolver
-keep,allowshrinking,allowobfuscation class io.netty.channel.SimpleChannelInboundHandler
-keep,allowshrinking,allowobfuscation class * extends io.netty.channel.SimpleChannelInboundHandler
-keep,allowshrinking,allowobfuscation class io.netty.channel.SimpleUserEventChannelHandler
-keep,allowshrinking,allowobfuscation class * extends io.netty.channel.SimpleUserEventChannelHandler
-keep,allowshrinking,allowobfuscation class io.netty.handler.codec.MessageToMessageEncoder
-keep,allowshrinking,allowobfuscation class * extends io.netty.handler.codec.MessageToMessageEncoder
-keep,allowshrinking,allowobfuscation class io.netty.handler.codec.MessageToMessageDecoder
-keep,allowshrinking,allowobfuscation class * extends io.netty.handler.codec.MessageToMessageDecoder
-keep,allowshrinking,allowobfuscation class io.netty.handler.codec.MessageToMessageCodec
-keep,allowshrinking,allowobfuscation class * extends io.netty.handler.codec.MessageToMessageCodec
-keep,allowshrinking,allowobfuscation class io.netty.handler.codec.MessageToByteEncoder
-keep,allowshrinking,allowobfuscation class * extends io.netty.handler.codec.MessageToByteEncoder
-keep,allowshrinking,allowobfuscation class io.netty.handler.codec.ByteToMessageCodec
-keep,allowshrinking,allowobfuscation class * extends io.netty.handler.codec.ByteToMessageCodec

# ChannelHandlerAdapter 通过运行时注解判断处理器是否可以共用。
-keepattributes RuntimeVisibleAnnotations
-keep,allowshrinking,allowoptimization,allowobfuscation @interface io.netty.channel.ChannelHandler$Sharable
-keep,allowshrinking,allowoptimization,allowobfuscation @io.netty.channel.ChannelHandler$Sharable class *

# ResourceLeakDetector.addExclusions 会按字符串查找这些声明方法。
-keepclassmembers,allowoptimization class io.netty.buffer.AbstractByteBufAllocator {
    *** toLeakAwareBuffer(...);
}
-keepclassmembers,allowoptimization class io.netty.buffer.AdvancedLeakAwareByteBuf {
    *** touch(...);
    *** recordLeakNonRefCountingOperation(...);
}
-keepclassmembers,allowoptimization class io.netty.util.ReferenceCountUtil {
    *** touch(...);
}

# Android 不进入 Java 9+ ProcessHandle 或 Java 24+ FFM cleaner 分支。
# PlatformDependent0 在 Android 将 javaVersion 固定为 6，cleaner 使用 NOOP。
-dontwarn java.lang.Module
-dontwarn java.lang.ProcessHandle
-dontwarn java.lang.foreign.AddressLayout
-dontwarn java.lang.foreign.Arena
-dontwarn java.lang.foreign.FunctionDescriptor
-dontwarn java.lang.foreign.Linker$Option
-dontwarn java.lang.foreign.Linker
-dontwarn java.lang.foreign.MemoryLayout
-dontwarn java.lang.foreign.MemorySegment
-dontwarn java.lang.foreign.SymbolLookup
-dontwarn java.lang.foreign.ValueLayout$OfLong
-dontwarn java.lang.foreign.ValueLayout

# Ktor 的桌面调试器探测捕获 Throwable；Netty 的 JMX PID 探测有 Android 回退。
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean

# Netty 的 JFR 分配事件只在 Java 15+ 且 FlightRecorder 可用时加载。
-dontwarn jdk.jfr.Category
-dontwarn jdk.jfr.Description
-dontwarn jdk.jfr.Enabled
-dontwarn jdk.jfr.Event
-dontwarn jdk.jfr.FlightRecorder
-dontwarn jdk.jfr.FlightRecorderListener
-dontwarn jdk.jfr.Label
-dontwarn jdk.jfr.Name
-dontwarn jdk.jfr.Registered

# 仅 Netty 的证书主机名诊断使用 LDAP DN 解析；本项目的 Netty 仅作接收端。
-dontwarn javax.naming.ldap.LdapName
-dontwarn javax.naming.ldap.Rdn

# 日志后端探测可回退 SLF4J / JDK，不引入其他日志实现。
-dontwarn org.apache.log4j.Level
-dontwarn org.apache.log4j.Logger
-dontwarn org.apache.log4j.Priority
-dontwarn org.apache.logging.log4j.Level
-dontwarn org.apache.logging.log4j.LogManager
-dontwarn org.apache.logging.log4j.Logger
-dontwarn org.apache.logging.log4j.message.MessageFactory
-dontwarn org.apache.logging.log4j.spi.ExtendedLogger
-dontwarn org.apache.logging.log4j.spi.ExtendedLoggerWrapper

# HTTP/2 已关闭；Netty 不使用外置 Conscrypt ALPN，系统 JSSE 不依赖此包。
-dontwarn org.conscrypt.BufferAllocator
-dontwarn org.conscrypt.Conscrypt
-dontwarn org.conscrypt.HandshakeListener
