plugins {
    java
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(project(":core"))
    testImplementation("junit:junit:4.13.2")
}

// Panel tasarımı tek kaynaktan: Android uygulamasının panel.html dosyası sunucuya da paketlenir.
tasks.processResources {
    from(rootProject.file("app/src/main/assets/panel.html"))
}

// Tek dosya (bağımlılıklar içinde): java -jar odapanel-server.jar /etc/odapanel/odapanel.properties
tasks.register<Jar>("serverJar") {
    archiveFileName.set("odapanel-server.jar")
    manifest { attributes["Main-Class"] = "tr.com.tks.odapanel.PanelServer" }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith("jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/versions/9/module-info.class")
}

// Kod analizi: tüm derleyici uyarıları hata (yayını durdurur)
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-options", "-Werror"))
    options.encoding = "UTF-8"
}
