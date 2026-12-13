@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package app.zapitch.core

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitAll
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnAttributes
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * Text kept in the Keychain under [service], one item per key, readable on this Mac only and only once it has been
 * unlocked since starting. The Keychain encrypts it, as Android's keystore does.
 */
internal class KeychainText(
    val service: String,
    /** How each item is kept. Only tests give others, to see what a refused save leaves. */
    private val kept: List<Pair<CFStringRef?, CFTypeRef?>>,
) {
    constructor(service: String) : this(
        service,
        listOf(kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly),
    )

    /** Null when there's none, or it can't be read, which means signing in again. */
    fun read(key: String): String? =
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status =
                withQuery(key, kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) {
                    SecItemCopyMatching(it, result.ptr)
                }
            if (status != errSecSuccess) return null
            val data = CFBridgingRelease(result.value) as? NSData ?: return null
            NSString.create(data, NSUTF8StringEncoding)?.toString()
        }

    /** Of every item, none of which is read. */
    fun keys(): List<String> =
        memScoped {
            val result = alloc<CFTypeRefVar>()
            val status =
                withQuery(null, kSecReturnAttributes to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitAll) {
                    SecItemCopyMatching(it, result.ptr)
                }
            if (status != errSecSuccess) return emptyList()
            val account = CFBridgingRelease(CFRetain(kSecAttrAccount))
            val items = CFBridgingRelease(result.value) as? List<*> ?: return emptyList()
            items.mapNotNull { (it as? Map<*, *>)?.get(account) as? String }
        }

    /** Replaces the item in place, so a refused save leaves the one before. */
    fun write(
        key: String,
        text: String,
    ) {
        val data = NSString.create(string = text).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val value = CFBridgingRetain(data)
        try {
            val item = listOf<Pair<CFTypeRef?, CFTypeRef?>>(kSecValueData to value) + kept
            var status = withDictionary(item) { changes -> withQuery(key) { SecItemUpdate(it, changes) } }
            if (status == errSecItemNotFound) status = withQuery(key, *item.toTypedArray()) { SecItemAdd(it, null) }
            check(status == errSecSuccess) { "The Keychain refused to save ($status)" }
        } finally {
            CFRelease(value)
        }
    }

    fun delete(key: String) {
        val status = withQuery(key) { SecItemDelete(it) }
        check(status == errSecSuccess || status == errSecItemNotFound) { "The Keychain refused to delete ($status)" }
    }

    /** For the item of [key], or every one when it's null. */
    private inline fun <T> withQuery(
        key: String?,
        vararg more: Pair<CFTypeRef?, CFTypeRef?>,
        use: (CFDictionaryRef?) -> T,
    ): T {
        val service = CFBridgingRetain(NSString.create(string = service))
        val account = key?.let { CFBridgingRetain(NSString.create(string = it)) }
        try {
            val query =
                listOfNotNull<Pair<CFTypeRef?, CFTypeRef?>>(
                    kSecClass to kSecClassGenericPassword,
                    kSecAttrService to service,
                    account?.let { kSecAttrAccount to it },
                ) + more
            return withDictionary(query, use)
        } finally {
            account?.let { CFRelease(it) }
            CFRelease(service)
        }
    }

    private inline fun <T> withDictionary(
        entries: List<Pair<CFTypeRef?, CFTypeRef?>>,
        use: (CFDictionaryRef?) -> T,
    ): T {
        val dictionary =
            CFDictionaryCreateMutable(
                null,
                0.convert(),
                kCFTypeDictionaryKeyCallBacks.ptr,
                kCFTypeDictionaryValueCallBacks.ptr,
            )
        try {
            for ((name, value) in entries) CFDictionaryAddValue(dictionary, name, value)
            return use(dictionary)
        } finally {
            CFRelease(dictionary)
        }
    }
}
