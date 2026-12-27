dependencies {
    // Neither is exposed in the public API. The universal jar relocates snakeyaml and leaves gson
    // out, since every platform provides it.
    implementation(libs.snakeyaml)
    implementation(libs.gson)
}
