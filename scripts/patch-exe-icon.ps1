param(
    [string]$ExePath,
    [string]$IconPath
)

$root = Split-Path -Parent $PSScriptRoot
if (-not $ExePath) {
    $libs = Join-Path $root 'JMCL\build\libs'
    $ExePath = (Get-ChildItem -Path $libs -Filter '*.exe' -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending |
        Select-Object -First 1).FullName
}
if (-not $IconPath) {
    $IconPath = Join-Path $root 'JMCL\image\jmcl.ico'
}

if (-not $ExePath) { throw "no launcher executable found under JMCL\build\libs" }
if (-not (Test-Path $ExePath)) { throw "exe not found: $ExePath" }
if (-not (Test-Path $IconPath)) { throw "ico not found: $IconPath" }

Add-Type -TypeDefinition @"
using System;
using System.IO;
using System.Runtime.InteropServices;

public static class PeIconPatcher
{
    private const int RT_ICON = 3;
    private const int RT_GROUP_ICON = 14;

    [DllImport("kernel32.dll", SetLastError = true, CharSet = CharSet.Unicode)]
    private static extern IntPtr BeginUpdateResource(string fileName, bool deleteExistingResources);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool UpdateResource(IntPtr hUpdate, IntPtr type, IntPtr name, ushort language, byte[] data, uint dataSize);

    [DllImport("kernel32.dll", SetLastError = true)]
    private static extern bool EndUpdateResource(IntPtr hUpdate, bool discard);

    public static string Patch(string exePath, string icoPath)
    {
        byte[] ico = File.ReadAllBytes(icoPath);
        if (BitConverter.ToUInt16(ico, 2) != 1)
            throw new InvalidDataException("not an icon file");
        int count = BitConverter.ToUInt16(ico, 4);
        if (count <= 0)
            throw new InvalidDataException("empty icon file");

        // Build the group icon directory that points at the RT_ICON entries we are about to add.
        using (var group = new MemoryStream())
        using (var writer = new BinaryWriter(group))
        {
            writer.Write((ushort)0);
            writer.Write((ushort)1);
            writer.Write((ushort)count);

            for (int i = 0; i < count; i++)
            {
                int entryOffset = 6 + i * 16;
                int dataSize = BitConverter.ToInt32(ico, entryOffset + 8);

                writer.Write(ico[entryOffset]);      // width
                writer.Write(ico[entryOffset + 1]);  // height
                writer.Write(ico[entryOffset + 2]);  // color count
                writer.Write(ico[entryOffset + 3]);  // reserved
                writer.Write(BitConverter.ToUInt16(ico, entryOffset + 4)); // planes
                writer.Write(BitConverter.ToUInt16(ico, entryOffset + 6)); // bit count
                writer.Write((uint)dataSize);
                writer.Write((ushort)(i + 1));       // icon id
            }
            writer.Flush();

            IntPtr handle = BeginUpdateResource(exePath, false);
            if (handle == IntPtr.Zero)
                throw new IOException("BeginUpdateResource failed: " + Marshal.GetLastWin32Error());

            bool ok = true;

            // Remove the pre-existing icon resources of the bundled launcher stub.
            UpdateResource(handle, (IntPtr)RT_GROUP_ICON, IntPtr.Zero, 0, null, 0);
            UpdateResource(handle, (IntPtr)RT_ICON, IntPtr.Zero, 0, null, 0);

            for (int i = 0; i < count; i++)
            {
                int entryOffset = 6 + i * 16;
                int dataSize = BitConverter.ToInt32(ico, entryOffset + 8);
                int dataOffset = BitConverter.ToInt32(ico, entryOffset + 12);
                byte[] image = new byte[dataSize];
                Array.Copy(ico, dataOffset, image, 0, dataSize);

                ok &= UpdateResource(handle, (IntPtr)RT_ICON, (IntPtr)(i + 1), 0, image, (uint)image.Length);
            }

            byte[] groupData = group.ToArray();
            ok &= UpdateResource(handle, (IntPtr)RT_GROUP_ICON, (IntPtr)1, 0, groupData, (uint)groupData.Length);

            if (!EndUpdateResource(handle, !ok))
                throw new IOException("EndUpdateResource failed: " + Marshal.GetLastWin32Error());

            if (!ok)
                throw new IOException("UpdateResource failed");

            return "patched " + exePath + " with " + count + " icon images";
        }
    }
}
"@

$backup = "$ExePath.bak"
Write-Output "backup: $backup"
Copy-Item -Path $ExePath -Destination $backup -Force

try {
    # UpdateResource rewrites the file through a temporary sibling file, which some sandboxed or
    # virus-scanned workspaces reject. Patch a copy in the temp directory and copy it back instead.
    $tempDir = Join-Path $env:TEMP ('jmcl-icon-' + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $tempDir -Force | Out-Null
    $tempExe = Join-Path $tempDir (Split-Path $ExePath -Leaf)
    Write-Output "copy to: $tempExe"
    Copy-Item -Path $ExePath -Destination $tempExe -Force

    Write-Output "patching"
    # 刚解压到临时目录的 exe 偶尔会被杀毒软件短暂占用，更新资源会失败，重试几次即可。
    $attempt = 0
    while ($true) {
        try {
            [PeIconPatcher]::Patch($tempExe, $IconPath)
            break
        } catch {
            $attempt++
            if ($attempt -ge 5) { throw }
            Write-Output ("retry " + $attempt + ": " + $_.Exception.Message)
            Start-Sleep -Seconds 1
        }
    }

    Write-Output "copy back"
    Copy-Item -Path $tempExe -Destination $ExePath -Force
    Remove-Item -Path $tempDir -Recurse -Force -ErrorAction SilentlyContinue
    Write-Output "done"
} catch {
    Copy-Item -Path $backup -Destination $ExePath -Force
    throw
}

Remove-Item -Path $backup -Force
