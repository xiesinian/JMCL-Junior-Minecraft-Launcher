/*
 * Hello Minecraft! Launcher
 * Copyright (C) 2026  huangyuhui <huanghongxun2008@126.com> and contributors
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
package org.jackhuang.hmcl.download;

import org.jackhuang.hmcl.util.io.NetworkUtils;
import org.jetbrains.annotations.NotNullByDefault;
import org.jetbrains.annotations.Nullable;
import org.jetbrains.annotations.Unmodifiable;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.List;

/// Download provider tuned for campus networks and other restricted networks.
///
/// The candidate order is:
///
/// 1. the self-hosted mailbox source shared from `xsn0315@126.com`;
/// 2. the Luogu-hosted source;
/// 3. domestic BMCLAPI mirrors, including a plain HTTP candidate for networks that block TLS to the mirror;
/// 4. the official Mojang hosts.
///
/// The mailbox and Luogu files are not uploaded yet, so those candidates currently fail with `404` and the
/// download moves on to the next candidate automatically. The mirror roots can be overridden without
/// recompiling through the `hmcl.campus.email.root` and `hmcl.campus.luogu.root` system properties.
///
/// The real download work is delegated to a [BMCLAPIDownloadProvider]; this class only reorders and extends
/// the candidate lists.
@NotNullByDefault
public final class CampusDownloadProvider implements DownloadProvider {

    /// Root of the self-hosted mailbox source; the highest-priority candidate.
    private static final String EMAIL_ROOT =
            System.getProperty("hmcl.campus.email.root", "https://xsn0315.github.io/jmcl-campus");

    /// Root of the Luogu-hosted source; used after the mailbox source.
    private static final String LUOGU_ROOT =
            System.getProperty("hmcl.campus.luogu.root", "https://cdn.luogu.com.cn/jmcl-campus");

    /// BMCLAPI root used as the primary mirror.
    private static final String BMCLAPI_ROOT = "https://bmclapi2.bangbang93.com";

    /// Plain HTTP BMCLAPI root used when HTTPS to the mirror is blocked.
    private static final String BMCLAPI_HTTP_ROOT = "http://bmclapi2.bangbang93.com";

    /// Official Mojang version manifest, used as the last resort.
    private static final String OFFICIAL_VERSION_MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest.json";

    /// Official Mojang asset object root, used as the last resort.
    private static final String OFFICIAL_ASSET_ROOT = "https://resources.download.minecraft.net";

    /// A single prefix replacement applied when mirroring third-party API hosts.
    ///
    /// @param source the URL prefix used by the original service
    /// @param target the URL prefix served by the domestic mirror
    private record Replacement(String source, String target) {
    }

    /// Domestic mirror replacements for mod repository APIs and CDNs, applied before the official hosts.
    private static final @Unmodifiable List<Replacement> MOD_MIRROR_REPLACEMENTS = List.of(
            new Replacement("https://api.modrinth.com", "https://mod.mcimirror.top/modrinth"),
            new Replacement("https://cdn.modrinth.com", "https://mod.mcimirror.top"),
            new Replacement("https://api.curseforge.com", "https://mod.mcimirror.top/curseforge"),
            new Replacement("https://edge.forgecdn.net", "https://mod.mcimirror.top")
    );

    /// The provider that performs the actual mirror rewriting and version list construction.
    private final BMCLAPIDownloadProvider delegate = new BMCLAPIDownloadProvider(BMCLAPI_ROOT);

    /// Creates the campus network download provider.
    public CampusDownloadProvider() {
    }

    /// Returns the version manifest candidates in priority order: mailbox, Luogu, BMCLAPI over HTTPS,
    /// BMCLAPI over HTTP, and finally the official manifest.
    @Override
    public List<URI> getVersionListURLs() {
        return List.of(
                NetworkUtils.toURI(EMAIL_ROOT + "/mc/game/version_manifest.json"),
                NetworkUtils.toURI(LUOGU_ROOT + "/mc/game/version_manifest.json"),
                NetworkUtils.toURI(BMCLAPI_ROOT + "/mc/game/version_manifest.json"),
                NetworkUtils.toURI(BMCLAPI_HTTP_ROOT + "/mc/game/version_manifest.json"),
                NetworkUtils.toURI(OFFICIAL_VERSION_MANIFEST)
        );
    }

    /// Returns the asset object candidates in the same priority order as [#getVersionListURLs()].
    ///
    /// @param assetObjectLocation the asset object location such as `ab/abcdef...`
    @Override
    public List<URI> getAssetObjectCandidates(String assetObjectLocation) {
        return List.of(
                NetworkUtils.toURI(EMAIL_ROOT + "/assets/" + assetObjectLocation),
                NetworkUtils.toURI(LUOGU_ROOT + "/assets/" + assetObjectLocation),
                NetworkUtils.toURI(BMCLAPI_ROOT + "/assets/" + assetObjectLocation),
                NetworkUtils.toURI(BMCLAPI_HTTP_ROOT + "/assets/" + assetObjectLocation),
                NetworkUtils.toURI(OFFICIAL_ASSET_ROOT + "/" + assetObjectLocation)
        );
    }

    /// Maps an arbitrary download URL onto a host-prefixed mirror layout.
    ///
    /// For example `https://piston-meta.mojang.com/mc/game/version_manifest.json` becomes
    /// `<root>/piston-meta.mojang.com/mc/game/version_manifest.json`.
    ///
    /// @param root the mirror root, without a trailing slash
    /// @param baseURL the original URL provided by Mojang, Forge or an addon repository
    /// @return the mirrored URL, or `null` when the original URL has no host and cannot be mapped
    private static @Nullable URI mirrorUri(String root, String baseURL) {
        try {
            URI uri = URI.create(baseURL);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            String path = uri.getRawPath() != null ? uri.getRawPath() : "";
            String query = uri.getRawQuery() != null ? "?" + uri.getRawQuery() : "";
            return NetworkUtils.toURI(root + "/" + host + path + query);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /// Injects the given URL, keeping the mirror rewriting rules of the delegated BMCLAPI provider.
    ///
    /// @param baseURL the original URL provided by Mojang, Forge or an addon repository
    /// @return the mirrored URL when a replacement matches, otherwise the original URL
    @Override
    public String injectURL(String baseURL) {
        return delegate.injectURL(baseURL);
    }

    /// Returns URL candidates for the given URL, listing the mailbox and Luogu sources first and the original
    /// host last.
    ///
    /// The candidate list is built in this order: the mailbox source, the Luogu source, domestic mod mirror
    /// replacements, the candidates produced by the delegated BMCLAPI provider, and finally the untouched
    /// original URL.
    ///
    /// @param baseURL the original URL provided by Mojang, Forge or an addon repository
    /// @return an immutable, de-duplicated candidate list that contains at least the original URL
    @Override
    public List<URI> injectURLWithCandidates(String baseURL) {
        LinkedHashSet<URI> candidates = new LinkedHashSet<>();

        URI mailboxCandidate = mirrorUri(EMAIL_ROOT, baseURL);
        if (mailboxCandidate != null) {
            candidates.add(mailboxCandidate);
        }

        URI luoguCandidate = mirrorUri(LUOGU_ROOT, baseURL);
        if (luoguCandidate != null) {
            candidates.add(luoguCandidate);
        }

        for (Replacement replacement : MOD_MIRROR_REPLACEMENTS) {
            if (baseURL.startsWith(replacement.source())) {
                candidates.add(NetworkUtils.toURI(replacement.target() + baseURL.substring(replacement.source().length())));
            }
        }

        candidates.addAll(delegate.injectURLWithCandidates(baseURL));
        candidates.add(NetworkUtils.toURI(baseURL));

        return List.copyOf(candidates);
    }

    /// Delegates version list lookup to the BMCLAPI provider so that mirrored version lists are used.
    ///
    /// @param id the version list identifier such as `game`, `forge` or `fabric`
    /// @return the mirrored version list
    /// @throws IllegalArgumentException if the version list does not exist
    @Override
    public VersionList<?> getVersionListById(String id) {
        return delegate.getVersionListById(id);
    }

    /// Returns the download concurrency supported by the delegated provider.
    @Override
    public int getConcurrency() {
        return delegate.getConcurrency();
    }

    /// Returns a description of this provider for logging purposes.
    @Override
    public String toString() {
        return "CampusDownloadProvider[" + BMCLAPI_ROOT + "]";
    }
}
