import org.jackhuang.hmcl.gradle.TerracottaConfigUpgradeTask
import org.jackhuang.hmcl.gradle.ci.GitHubActionUtils
import org.jackhuang.hmcl.gradle.ci.JenkinsUtils
import org.jackhuang.hmcl.gradle.l10n.CheckTranslations
import org.jackhuang.hmcl.gradle.l10n.CreateLanguageList
import org.jackhuang.hmcl.gradle.l10n.CreateLocaleNamesResourceBundle
import org.jackhuang.hmcl.gradle.l10n.UpsideDownTranslate
import org.jackhuang.hmcl.gradle.mod.ParseModDataTask
import org.jackhuang.hmcl.gradle.pack.CreateDeb
import org.jackhuang.hmcl.gradle.pack.ReleaseType
import org.jackhuang.hmcl.gradle.utils.PropertiesUtils
import java.io.BufferedOutputStream
import java.net.URI
import java.nio.file.FileSystems
import java.nio.file.Files
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.shadow)
}

val projectConfig = PropertiesUtils.load(rootProject.file("config/project.properties").toPath())

val isOfficial = JenkinsUtils.IS_ON_CI || GitHubActionUtils.IS_ON_OFFICIAL_REPO

val versionType = System.getenv("VERSION_TYPE") ?: if (isOfficial) "nightly" else "unofficial"
val versionRoot = System.getenv("VERSION_ROOT") ?: projectConfig.getProperty("versionRoot") ?: "3"

val microsoftAuthId = System.getenv("MICROSOFT_AUTH_ID") ?: ""
val curseForgeApiKey = System.getenv("CURSEFORGE_API_KEY") ?: ""

val launcherExe = System.getenv("HMCL_LAUNCHER_EXE") ?: ""

val buildNumber = System.getenv("BUILD_NUMBER")?.toInt()
if (buildNumber != null) {
    version = if (JenkinsUtils.IS_ON_CI && versionType == "dev") {
        "$versionRoot.0.$buildNumber"
    } else {
        "$versionRoot.$buildNumber"
    }
} else {
    val shortCommit = System.getenv("GITHUB_SHA")?.lowercase()?.substring(0, 7)
    version = if (shortCommit.isNullOrBlank()) {
        versionRoot
    } else if (isOfficial) {
        "$versionRoot.dev-$shortCommit"
    } else {
        "$versionRoot.unofficial-$shortCommit"
    }
}

val embedResources by configurations.registering

dependencies {
    implementation(project(":JMCLCore"))
    implementation(project(":JMCLBoot"))
    implementation("libs:JFoenix")
    implementation(libs.jwebp)
    implementation(libs.fxsvgimage)
    implementation(libs.java.info)
    implementation(libs.monet.fx)
    implementation(libs.nayuki.qrcodegen)
    implementation(libs.uuid.tools)

    testImplementation(libs.jimfs)

    if (launcherExe.isBlank()) {
        implementation(libs.hmclauncher)
    }

    embedResources(libs.authlib.injector)
    embedResources(libs.lwjgl.unsafe.agent)
}

fun digest(algorithm: String, bytes: ByteArray): ByteArray = MessageDigest.getInstance(algorithm).digest(bytes)

fun createChecksum(file: File) {
    val algorithms = linkedMapOf(
        "SHA-1" to "sha1",
        "SHA-256" to "sha256",
        "SHA-512" to "sha512"
    )

    algorithms.forEach { (algorithm, ext) ->
        File(file.parentFile, "${file.name}.$ext").writeText(
            digest(algorithm, file.readBytes()).joinToString(separator = "", postfix = "\n") { "%02x".format(it) }
        )
    }
}

fun attachSignature(jar: File) {
    val keyLocation = System.getenv("HMCL_SIGNATURE_KEY")
    if (keyLocation == null) {
        logger.warn("Missing signature key")
        return
    }

    val privatekey = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(File(keyLocation).readBytes()))
    val signer = Signature.getInstance("SHA512withRSA")
    signer.initSign(privatekey)
    ZipFile(jar).use { zip ->
        zip.stream()
            .sorted(Comparator.comparing { it.name })
            .filter { it.name != "META-INF/hmcl_signature" }
            .forEach {
                signer.update(digest("SHA-512", it.name.toByteArray()))
                signer.update(digest("SHA-512", zip.getInputStream(it).readBytes()))
            }
    }
    val signature = signer.sign()
    FileSystems.newFileSystem(URI.create("jar:" + jar.toURI()), emptyMap<String, Any>()).use { zipfs ->
        Files.newOutputStream(zipfs.getPath("META-INF/hmcl_signature")).use { it.write(signature) }
    }
}

tasks.withType<JavaCompile> {
    sourceCompatibility = "17"
    targetCompatibility = "17"
}

tasks.checkstyleMain {
    // Third-party code is not checked
    exclude("**/org/jackhuang/hmcl/ui/image/apng/**")
}

val addOpens = listOf(
    "java.base/java.lang",
    "java.base/java.lang.reflect",
    "java.base/jdk.internal.loader",
    "javafx.base/com.sun.javafx.binding",
    "javafx.base/com.sun.javafx.event",
    "javafx.base/com.sun.javafx.runtime",
    "javafx.base/javafx.beans.property",
    "javafx.graphics/javafx.css",
    "javafx.graphics/javafx.stage",
    "javafx.graphics/javafx.scene",
    "javafx.graphics/com.sun.glass.ui",
    "javafx.graphics/com.sun.javafx.stage",
    "javafx.graphics/com.sun.javafx.util",
    "javafx.graphics/com.sun.prism",
    "javafx.controls/com.sun.javafx.scene.control",
    "javafx.controls/com.sun.javafx.scene.control.behavior",
    "javafx.graphics/com.sun.javafx.tk.quantum",
    "javafx.controls/javafx.scene.control.skin",
    "jdk.attach/sun.tools.attach",
)

tasks.compileJava {
    options.compilerArgs.addAll(addOpens.map { "--add-exports=$it=ALL-UNNAMED" })
}

val hmclProperties = buildList {
    add("hmcl.version" to project.version.toString())
    add("hmcl.add-opens" to addOpens.joinToString(" "))
    System.getenv("GITHUB_SHA")?.let {
        add("hmcl.version.hash" to it)
    }
    add("hmcl.version.type" to versionType)
    add("hmcl.microsoft.auth.id" to microsoftAuthId)
    add("hmcl.curseforge.apikey" to curseForgeApiKey)
    add("hmcl.authlib-injector.version" to libs.authlib.injector.get().version!!)
    add("hmcl.lwjgl-unsafe-agent.version" to libs.lwjgl.unsafe.agent.get().version!!)
}

val hmclPropertiesFile = layout.buildDirectory.file("hmcl.properties")
val createPropertiesFile by tasks.registering {
    outputs.file(hmclPropertiesFile)
    hmclProperties.forEach { (k, v) -> inputs.property(k, v) }

    doLast {
        val targetFile = hmclPropertiesFile.get().asFile
        targetFile.parentFile.mkdir()
        targetFile.bufferedWriter().use {
            for ((k, v) in hmclProperties) {
                it.write("$k=$v\n")
            }
        }
    }
}

tasks.jar {
    enabled = false
    dependsOn(tasks["shadowJar"])
}

val jarPath = tasks.jar.get().archiveFile.get().asFile

tasks.shadowJar {
    dependsOn(createPropertiesFile)

    archiveClassifier.set(null as String?)

    exclude("**/package-info.class")
    exclude("META-INF/maven/**")

    exclude("META-INF/services/javax.imageio.spi.ImageReaderSpi")
    exclude("META-INF/services/javax.imageio.spi.ImageInputStreamSpi")

    listOf(
        "aix-*", "sunos-*", "openbsd-*", "dragonflybsd-*", "freebsd-*", "linux-*",
        "*-ppc", "*-ppc64le", "*-s390x", "*-armel",
    ).forEach { exclude("com/sun/jna/$it/**") }

    minimize {
        exclude(dependency("com.google.code.gson:.*:.*"))
        exclude(dependency("net.java.dev.jna:jna:.*"))
        exclude(dependency("libs:JFoenix:.*"))
        exclude(project(":JMCLBoot"))
    }

    manifest.attributes(
        "Created-By" to "Copyright(c) 2013-2025 huangyuhui.",
        "Implementation-Version" to project.version.toString(),
        "Main-Class" to "org.jackhuang.hmcl.Main",
        "Multi-Release" to "true",
        "Add-Opens" to addOpens.joinToString(" "),
        "Enable-Native-Access" to "ALL-UNNAMED",
        "Enable-Final-Field-Mutation" to "ALL-UNNAMED",
    )

    if (launcherExe.isNotBlank()) {
        into("assets") {
            from(file(launcherExe))
        }
    }

    doLast {
        attachSignature(jarPath)
        createChecksum(jarPath)
    }
}

val bundleCraftAssets by tasks.registering {
    group = "build"
    description = "Bundle vanilla item textures from the local Minecraft installation"

    val outputDir = layout.buildDirectory.dir("generated/craft-bundle")
    outputs.dir(outputDir)
    outputs.upToDateWhen { false }

    doLast {
        val target = outputDir.get().asFile
        target.mkdirs()

        fun detectGameDirectory(): File? {
            val explicit = (project.findProperty("craftGameDir") as String?) ?: System.getenv("CRAFT_GAME_DIR")
            if (!explicit.isNullOrBlank()) {
                return File(explicit)
            }
            val appData = System.getenv("APPDATA") ?: return null
            val config = File(appData, ".hmcl/config/user-game-directories.json")
            if (config.isFile) {
                val match = Regex("\"path\"\\s*:\\s*\"([^\"]+)\"").find(config.readText())
                if (match != null) {
                    return File(match.groupValues[1].replace("\\\\", "\\"))
                }
            }
            return File(appData, ".minecraft")
        }

        fun decodeLang(value: String): String {
            val builder = StringBuilder()
            var index = 0
            while (index < value.length) {
                val ch = value[index]
                if (ch == '\\' && index + 1 < value.length) {
                    when (val next = value[index + 1]) {
                        'u' -> {
                            if (index + 5 < value.length) {
                                builder.append(value.substring(index + 2, index + 6).toInt(16).toChar())
                                index += 6
                                continue
                            }
                        }

                        'n' -> builder.append('\n')
                        't' -> builder.append('\t')
                        '"' -> builder.append('"')
                        '\\' -> builder.append('\\')
                        else -> builder.append(next)
                    }
                    index += 2
                } else {
                    builder.append(ch)
                    index++
                }
            }
            return builder.toString()
        }

        val langRegex = Regex("\"(?:item|block)\\.minecraft\\.([a-zA-Z0-9_]+)\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")

        fun parseLang(text: String, names: MutableMap<String, String>) {
            langRegex.findAll(text).forEach { match ->
                names[match.groupValues[1]] = decodeLang(match.groupValues[2])
            }
        }

        val gameDir = detectGameDirectory()
        if (gameDir == null || !gameDir.isDirectory) {
            logger.warn("Minecraft game directory not found; skipping bundled textures.")
            return@doLast
        }

        val jar = gameDir.resolve("versions").listFiles()?.asSequence()
            ?.flatMap { version -> version.listFiles()?.asSequence() ?: emptySequence() }
            ?.filter { it.isFile && it.extension.equals("jar", true) }
            ?.maxByOrNull { it.lastModified() }
        if (jar == null) {
            logger.warn("No Minecraft client jar found in $gameDir; skipping bundled textures.")
            return@doLast
        }

        val englishNames = HashMap<String, String>()
        val chineseNames = HashMap<String, String>()
        val ids = LinkedHashSet<String>()
        val texturePrefix = "assets/minecraft/textures/"

        val textureBundle = target.resolve("assets/craft/textures.zip")
        textureBundle.parentFile.mkdirs()

        ZipFile(jar).use { zip ->
            ZipOutputStream(BufferedOutputStream(textureBundle.outputStream())).use { bundle ->
                zip.entries().toList().forEach { entry ->
                    val entryName = entry.name
                    if (entryName == "assets/minecraft/lang/en_us.json") {
                        zip.getInputStream(entry).reader(Charsets.UTF_8).use { reader ->
                            parseLang(reader.readText(), englishNames)
                        }
                    } else if (entryName.startsWith(texturePrefix) && entryName.endsWith(".png")) {
                        val relative = entryName.removePrefix(texturePrefix)
                        val directory = relative.substringBefore('/', "")
                        val fileName = relative.substringAfter('/', "")
                        if (directory !in setOf("item", "block", "items", "blocks")
                            || fileName.isEmpty() || fileName.contains('/')) {
                            return@forEach
                        }
                        bundle.putNextEntry(ZipEntry("$directory/$fileName"))
                        zip.getInputStream(entry).use { input -> input.copyTo(bundle) }
                        bundle.closeEntry()
                        ids.add(fileName.removeSuffix(".png"))
                    }
                }
            }
        }

        val indexFile = gameDir.resolve("assets/indexes").listFiles()
            ?.filter { it.isFile && it.extension == "json" }
            ?.maxByOrNull { it.lastModified() }
        if (indexFile != null) {
            val hash = Regex("\"minecraft/lang/zh_cn\\.json\"\\s*:\\s*\\{\\s*\"hash\"\\s*:\\s*\"([0-9a-f]+)\"")
                .find(indexFile.readText())?.groupValues?.get(1)
            if (hash != null) {
                val objectFile = gameDir.resolve("assets/objects/${hash.take(2)}/$hash")
                if (objectFile.isFile) {
                    parseLang(objectFile.readText(), chineseNames)
                }
            }
        }

        val manifest = target.resolve("assets/craft/items.tsv")
        manifest.parentFile.mkdirs()
        manifest.bufferedWriter(Charsets.UTF_8).use { writer ->
            ids.sorted().forEach { id ->
                if (id.contains("overlay")) {
                    return@forEach
                }
                val english = englishNames[id]
                if (englishNames.isNotEmpty() && english == null) {
                    return@forEach
                }
                val name = english ?: id.split('_').joinToString(" ") { part -> part.replaceFirstChar { it.uppercase() } }
                val chinese = chineseNames[id] ?: name
                writer.write("$id\t$name\t$chinese\n")
            }
        }
        logger.lifecycle("Bundled ${ids.size} vanilla item textures from ${jar.name}")
    }
}

tasks.processResources {
    dependsOn(createPropertiesFile)
    dependsOn(upsideDownTranslate)
    dependsOn(createLocaleNamesResourceBundle)
    dependsOn(createLanguageList)
    dependsOn(bundleCraftAssets)

    from(bundleCraftAssets)

    into("assets/") {
        from(hmclPropertiesFile)
        from(embedResources)
    }

    into("assets/lang") {
        from(createLanguageList.map { it.outputFile })
        from(upsideDownTranslate.map { it.outputFile })
        from(createLocaleNamesResourceBundle.map { it.outputDirectory })
    }

    inputs.property("terracotta_version", libs.versions.terracotta)
    doLast {
        upgradeTerracottaConfig.get().checkValid()
    }
}

fun artifactFile(ext: String) = jarPath.resolveSibling(jarPath.nameWithoutExtension + '.' + ext)

val makeExecutables by tasks.registering {
    val extensions = listOf("exe", "sh")

    dependsOn(tasks.jar)

    inputs.file(jarPath)
    outputs.files(extensions.map { artifactFile(it) })

    doLast {
        val jarContent = jarPath.readBytes()

        val iconFile = layout.projectDirectory.file("image/jmcl.ico").asFile
        val patchScript = rootProject.layout.projectDirectory.file("scripts/patch-exe-icon.ps1").asFile
        val patchIcon = System.getProperty("os.name").lowercase().startsWith("windows")
                && iconFile.exists() && patchScript.exists()

        val stringsScript = rootProject.layout.projectDirectory.file("scripts/patch-exe-strings.ps1").asFile
        val patchStrings = System.getProperty("os.name").lowercase().startsWith("windows")
                && stringsScript.exists()

        ZipFile(jarPath).use { zipFile ->
            for (extension in extensions) {
                val output = artifactFile(extension)
                val entry = zipFile.getEntry("assets/HMCLauncher.$extension")
                    ?: throw GradleException("HMCLauncher.$extension not found")

                val stub: ByteArray = if (extension == "exe" && (patchIcon || patchStrings)) {
                    // The icon must be replaced on the bare launcher stub: rewriting the resources of the
                    // finished executable would drop the jar payload appended after the PE image.
                    val tempStub = File.createTempFile("character-launcher-stub", ".exe")
                    try {
                        zipFile.getInputStream(entry).use { input ->
                            tempStub.outputStream().use { input.copyTo(it) }
                        }
                        providers.exec {
                            commandLine(
                                "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                                patchScript.absolutePath,
                                "-ExePath", tempStub.absolutePath,
                                "-IconPath", iconFile.absolutePath
                            )
                        }.result.get()
                        if (patchStrings) {
                            // The stub still shows "HMCL requires Java 17" when no Java is installed.
                            providers.exec {
                                commandLine(
                                    "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File",
                                    stringsScript.absolutePath,
                                    "-ExePath", tempStub.absolutePath
                                )
                            }.result.get()
                        }
                        tempStub.readBytes()
                    } finally {
                        tempStub.delete()
                    }
                } else {
                    zipFile.getInputStream(entry).use { it.readBytes() }
                }

                output.outputStream().use { outputStream ->
                    outputStream.write(stub)
                    outputStream.write(jarContent)
                }

                createChecksum(output)
            }
        }
    }
}

val makeDeb by tasks.registering(CreateDeb::class) {
    dependsOn(makeExecutables)

    val debFile = layout.file(provider { artifactFile("deb") })

    val debChannel = when (versionType) {
        "stable" -> ReleaseType.STABLE
        "dev" -> ReleaseType.DEVELOPMENT
        else -> ReleaseType.NIGHTLY
    }

    version.set(project.version.toString())
    releaseType.set(debChannel)
    appShFile.set(layout.file(provider { artifactFile("sh") }))
    iconFile.set(layout.projectDirectory.file("image/hmcl.png"))
    outputFile.set(debFile)

    doLast {
        createChecksum(debFile.get().asFile)
    }
}

tasks.build {
    dependsOn(makeExecutables)
    dependsOn(makeDeb)
}

fun parseToolOptions(options: String?): MutableList<String> {
    if (options == null)
        return mutableListOf()

    val builder = StringBuilder()
    val result = mutableListOf<String>()

    var offset = 0

    loop@ while (offset < options.length) {
        val ch = options[offset]
        if (Character.isWhitespace(ch)) {
            if (builder.isNotEmpty()) {
                result += builder.toString()
                builder.clear()
            }

            while (offset < options.length && Character.isWhitespace(options[offset])) {
                offset++
            }

            continue@loop
        }

        if (ch == '\'' || ch == '"') {
            offset++

            while (offset < options.length) {
                val ch2 = options[offset++]
                if (ch2 != ch) {
                    builder.append(ch2)
                } else {
                    continue@loop
                }
            }

            throw GradleException("Unmatched quote in $options")
        }

        builder.append(ch)
        offset++
    }

    if (builder.isNotEmpty()) {
        result += builder.toString()
    }

    return result
}

// For IntelliJ IDEA
tasks.withType<JavaExec> {
    if (name != "run") {
        jvmArgs(addOpens.map { "--add-opens=$it=ALL-UNNAMED" })
//        if (javaVersion >= JavaVersion.VERSION_24) {
//            jvmArgs("--enable-native-access=ALL-UNNAMED")
//        }
    }
}

tasks.register<JavaExec>("run") {
    dependsOn(tasks.jar)

    group = "application"

    classpath = files(jarPath)
    workingDir = rootProject.rootDir

    val vmOptions = parseToolOptions(System.getenv("HMCL_JAVA_OPTS") ?: "-Xmx1g")
    if (vmOptions.none { it.startsWith("-Dhmcl.offline.auth.restricted=") })
        vmOptions += "-Dhmcl.offline.auth.restricted=false"

    jvmArgs(vmOptions)

    val hmclJavaHome = System.getenv("HMCL_JAVA_HOME")
    if (hmclJavaHome != null) {
        this.executable(
            file(hmclJavaHome).resolve("bin")
                .resolve(if (System.getProperty("os.name").lowercase().startsWith("windows")) "java.exe" else "java")
        )
    }

    doFirst {
        logger.quiet("HMCL_JAVA_OPTS: {}", vmOptions)
        logger.quiet("HMCL_JAVA_HOME: {}", hmclJavaHome ?: System.getProperty("java.home"))
    }
}

// terracotta

val upgradeTerracottaConfig = tasks.register<TerracottaConfigUpgradeTask>("upgradeTerracottaConfig") {
    val destination = layout.projectDirectory.file("src/main/resources/assets/terracotta.json")
    val source = layout.projectDirectory.file("terracotta-template.json");

    classifiers.set(
        listOf(
            "windows-x86_64", "windows-arm64",
            "macos-x86_64", "macos-arm64",
            "linux-x86_64", "linux-arm64", "linux-loongarch64", "linux-riscv64",
            "freebsd-x86_64"
        )
    )

    version.set(libs.versions.terracotta)
    downloadURL.set($$"https://github.com/burningtnt/Terracotta/releases/download/v${version}/terracotta-${version}-${classifier}-pkg.tar.gz")

    templateFile.set(source)
    outputFile.set(destination)
}

// Check Translations

tasks.register<CheckTranslations>("checkTranslations") {
    val dir = layout.projectDirectory.dir("src/main/resources/assets/lang")

    englishFile.set(dir.file("I18N.properties"))
    simplifiedChineseFile.set(dir.file("I18N_zh_CN.properties"))
    traditionalChineseFile.set(dir.file("I18N_zh.properties"))
    classicalChineseFile.set(dir.file("I18N_lzh.properties"))
}

// l10n

val generatedDir = layout.buildDirectory.dir("generated")

val upsideDownTranslate by tasks.registering(UpsideDownTranslate::class) {
    inputFile.set(layout.projectDirectory.file("src/main/resources/assets/lang/I18N.properties"))
    outputFile.set(generatedDir.map { it.file("generated/i18n/I18N_en_Qabs.properties") })
}

val createLanguageList by tasks.registering(CreateLanguageList::class) {
    resourceBundleDir.set(layout.projectDirectory.dir("src/main/resources/assets/lang"))
    resourceBundleBaseName.set("I18N")
    additionalLanguages.set(listOf("en-Qabs"))
    outputFile.set(generatedDir.map { it.file("languages.json") })
}

val createLocaleNamesResourceBundle by tasks.registering(CreateLocaleNamesResourceBundle::class) {
    dependsOn(createLanguageList)

    languagesFile.set(createLanguageList.flatMap { it.outputFile })
    outputDirectory.set(generatedDir.map { it.dir("generated/LocaleNames") })
}

// mcmod data

tasks.register<ParseModDataTask>("parseModData") {
    inputFile.set(layout.projectDirectory.file("mod.json"))
    outputFile.set(layout.projectDirectory.file("src/main/resources/assets/mod_data.txt"))
}

tasks.register<ParseModDataTask>("parseModPackData") {
    inputFile.set(layout.projectDirectory.file("modpack.json"))
    outputFile.set(layout.projectDirectory.file("src/main/resources/assets/modpack_data.txt"))
}
