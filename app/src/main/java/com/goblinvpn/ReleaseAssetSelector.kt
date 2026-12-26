package com.goblinvpn

internal data class ReleaseAsset(
    val name: String,
    val downloadUrl: String
)

internal data class ReleaseApkSelection(
    val apk: ReleaseAsset,
    val checksum: ReleaseAsset?
)

internal fun selectReleaseApk(
    assets: List<ReleaseAsset>,
    supportedAbis: List<String>
): ReleaseApkSelection? {
    val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
    val selectedApk = supportedAbis.firstNotNullOfOrNull { abi ->
        apkAssets.firstOrNull { asset ->
            Regex("(?:^|[-_])${Regex.escape(abi)}(?:$|[-_.])", RegexOption.IGNORE_CASE)
                .containsMatchIn(asset.name)
        }
    } ?: apkAssets.singleOrNull()?.takeIf { asset ->
        listOf("arm64-v8a", "armeabi-v7a", "x86", "x86_64").none { abi ->
            Regex("(?:^|[-_])${Regex.escape(abi)}(?:$|[-_.])", RegexOption.IGNORE_CASE)
                .containsMatchIn(asset.name)
        }
    } ?: return null

    val checksum = assets.firstOrNull {
        it.name.equals("${selectedApk.name}.sha256", ignoreCase = true)
    }
    return ReleaseApkSelection(selectedApk, checksum)
}
