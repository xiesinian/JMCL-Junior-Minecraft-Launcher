/*
 * JMCL - Junior Minecraft Launcher
 * Copyright (C) 2026 xiesinian and liangchen
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package org.jackhuang.hmcl.setting;

import org.jackhuang.hmcl.Metadata;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Unmodifiable;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/// Scans the local system for Minecraft game directories created by other launchers.
///
/// Only well-known locations are probed: the roaming `%APPDATA%\.minecraft` folder shared by the official
/// launcher and PCL, a PCL portable layout, the user home `.minecraft`, the root of every file system root and
/// the launcher working directory. A folder counts as a game directory when it contains launcher metadata or
/// a recognizable Minecraft layout, so unrelated `.minecraft` folders are ignored.
///
/// PCL custom game directories recorded in its own configuration files are intentionally not parsed.
@NotNullByDefault
public final class InstalledLauncherScanner {

    /// Prevents instantiation.
    private InstalledLauncherScanner() {
    }

    /// Returns the game directories used by other launchers on this machine.
    ///
    /// The returned list contains normalized absolute paths sorted in path order; it may be empty when no other
    /// launcher installation is detected.
    ///
    /// @return an immutable list of detected game directories
    public static @Unmodifiable List<Path> findGameDirectories() {
        Set<Path> candidates = new LinkedHashSet<>();

        String appData = System.getenv("APPDATA");
        if (appData != null) {
            addCandidate(candidates, Path.of(appData, ".minecraft"));
            addCandidate(candidates, Path.of(appData, "PCL", ".minecraft"));
        }

        String userHome = System.getProperty("user.home");
        if (userHome != null) {
            addCandidate(candidates, Path.of(userHome, ".minecraft"));
        }

        for (File root : File.listRoots()) {
            addCandidate(candidates, root.toPath().resolve(".minecraft"));
        }

        addCandidate(candidates, Metadata.CURRENT_DIRECTORY.resolve(".minecraft"));

        List<Path> result = new ArrayList<>(candidates.size());
        for (Path candidate : candidates) {
            if (isGameDirectory(candidate)) {
                result.add(candidate);
            }
        }
        result.sort(Comparator.comparing(Path::toString));

        return List.copyOf(result);
    }

    /// Adds the given path to the candidate set when it can be normalized to an absolute path.
    ///
    /// @param candidates the candidate set being built
    /// @param path the candidate path to add
    private static void addCandidate(Set<Path> candidates, Path path) {
        try {
            candidates.add(path.toAbsolutePath().normalize());
        } catch (InvalidPathException ignored) {
            // Ignore candidates whose path cannot be normalized on this system.
        }
    }

    /// Returns whether the given directory looks like a Minecraft game directory.
    ///
    /// @param path the directory to inspect
    /// @return `true` when the directory exists and contains launcher metadata or a Minecraft layout
    private static boolean isGameDirectory(Path path) {
        if (!Files.isDirectory(path)) {
            return false;
        }

        if (Files.isRegularFile(path.resolve("launcher_profiles.json"))
                || Files.isRegularFile(path.resolve("options.txt"))) {
            return true;
        }

        Path versions = path.resolve("versions");
        if (Files.isDirectory(versions)) {
            try (var children = Files.list(versions)) {
                if (children.findAny().isPresent()) {
                    return true;
                }
            } catch (Exception ignored) {
                // Fall through to the remaining checks.
            }
        }

        return Files.isDirectory(path.resolve("mods")) && Files.isDirectory(path.resolve("saves"));
    }
}
