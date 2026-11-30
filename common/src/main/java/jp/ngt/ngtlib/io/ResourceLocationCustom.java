/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.io;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public final class ResourceLocationCustom extends ResourceLocation {
    private final String rawDomain;
    private final String rawPath;

    public ResourceLocationCustom(String name) {
        this(getDomain(name), getPath(name));
    }

    public ResourceLocationCustom(String domain, String path) {
        // port: 1.12.2 ResourceLocation(String, String) lower-cased both parts and did not validate them.
        // 1.20.4's public constructor rejects upper case / other characters, so use the protected
        // non-validating constructor with the same lower-cased values.
        super(domain.toLowerCase(Locale.ROOT), path.toLowerCase(Locale.ROOT), null);
        this.rawDomain = domain;
        this.rawPath = path;
    }

    private static String getDomain(String name) {
        return name.contains(":") ? name.split(":")[0] : "minecraft";
    }

    private static String getPath(String name) {
        return name.contains(":") ? name.split(":")[1] : name;
    }

    /**
     * 1.12.2 name of {@link #getNamespace()}, kept for scripts.
     */
    public String getResourceDomain() {
        return this.rawDomain;
    }

    /**
     * 1.12.2 name of {@link #getPath()}, kept for scripts.
     */
    public String getResourcePath() {
        return this.rawPath;
    }

    @Override
    public String getNamespace() {
        return this.rawDomain;
    }

    @Override
    public String getPath() {
        return this.rawPath;
    }

    @Override
    public String toString() {
        return this.rawDomain + ':' + this.rawPath;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        } else if (obj instanceof ResourceLocation) {
            ResourceLocation res = (ResourceLocation) obj;
            return res.getNamespace().equals(this.getNamespace()) && res.getPath().equals(this.getPath());
        }
        return super.equals(obj);
    }

    @Override
    public int hashCode() {
        return 31 * this.getNamespace().hashCode() + this.getPath().hashCode();
    }

    @Override
    public int compareTo(ResourceLocation location) {
        int i = this.getNamespace().compareTo(location.getNamespace());
        if (i == 0) {
            i = this.getPath().compareTo(location.getPath());
        }
        return i;
    }
}
