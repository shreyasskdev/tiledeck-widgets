import Foundation
import Security

/// Where the login is kept. The closures let tests use memory in place of the keychain.
struct AccountVault {
    var load: () -> Account?
    var save: (Account) -> Void
    var delete: () -> Void

    static var keychain: AccountVault {
        AccountVault(load: KeychainHelper.loadAccount, save: KeychainHelper.saveAccount, delete: KeychainHelper.deleteAccount)
    }
}

enum KeychainHelper {
    private static let service = "io.github.shreyasskdev.tiledeck"
    private static let accountKey = "etlab.account"

    static func saveAccount(_ account: Account) {
        guard let data = try? JSONEncoder().encode(account) else { return }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
        ]
        SecItemDelete(query as CFDictionary)
        var addQuery = query
        addQuery[kSecValueData as String] = data
        addQuery[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(addQuery as CFDictionary, nil)
    }

    static func loadAccount() -> Account? {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var result: AnyObject?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        guard status == errSecSuccess, let data = result as? Data else { return nil }
        return try? JSONDecoder().decode(Account.self, from: data)
    }

    static func deleteAccount() {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: accountKey,
        ]
        SecItemDelete(query as CFDictionary)
    }
}
