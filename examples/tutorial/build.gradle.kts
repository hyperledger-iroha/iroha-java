val ktorVer = project.properties["ktorVer"] as String

dependencies {
    implementation(project(":admin-client"))

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
    implementation("io.ktor:ktor-client-logging:$ktorVer")
}
