plugins {
    java
}

group = "com.br"
version = "1.0-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(25)
    }
}

repositories {
    mavenCentral()
}

val jacksonVersion = "2.21.8"

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("com.fasterxml.jackson.core:jackson-databind:$jacksonVersion")
    testImplementation("com.fasterxml.jackson.dataformat:jackson-dataformat-yaml:$jacksonVersion")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()

    // Os testes batem numa API externa: sem API_BASE_URL eles são ignorados e o resultado não é reaproveitado.
    val apiBaseUrl = providers.environmentVariable("API_BASE_URL")
    inputs.property("apiConfigured", apiBaseUrl.map { true }.orElse(false))
    outputs.upToDateWhen { !apiBaseUrl.isPresent }
    outputs.doNotCacheIf("Os resultados dependem da API externa") { apiBaseUrl.isPresent }
}
