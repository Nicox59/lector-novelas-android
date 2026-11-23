param(
    [Parameter(Mandatory = $true)]
    [ValidateSet('Export', 'Restore')][string]$Mode,
    [string]$KeyPath = (Join-Path $PSScriptRoot '../signing/reader.keystore'),
    [string]$BackupPath = (Join-Path $PSScriptRoot '../signing/reader.keystore.enc'),
    [System.Security.SecureString]$Passphrase,
    [switch]$Force
)

# Compatible with Windows PowerShell 5.1 and PowerShell 7; no external modules.
# Encrypt-then-MAC: AES-256-CBC + HMAC-SHA256, separate keys from PBKDF2-SHA256.
$ErrorActionPreference = 'Stop'
[byte[]]$magic = [Text.Encoding]::ASCII.GetBytes('LECTOR-SIGNING-KEY-V1')
if ($null -eq $Passphrase) { $Passphrase = Read-Host 'Contraseña del respaldo de firma' -AsSecureString }

function Join-ByteArrays([byte[][]]$Parts) {
    $length = 0
    foreach ($part in $Parts) { $length += $part.Length }
    [byte[]]$joined = New-Object byte[] $length
    $offset = 0
    foreach ($part in $Parts) {
        [Array]::Copy($part, 0, $joined, $offset, $part.Length)
        $offset += $part.Length
    }
    return ,$joined
}

$bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Passphrase)
try {
    $password = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    if ($password.Length -lt 16) { throw 'Usa una contraseña de respaldo de al menos 16 caracteres.' }
    if ($Mode -eq 'Export') {
        if ((Test-Path -LiteralPath $BackupPath) -and !$Force) { throw 'El respaldo ya existe; no se reemplazó.' }
        [byte[]]$plain = [IO.File]::ReadAllBytes((Resolve-Path -LiteralPath $KeyPath).Path)
        [byte[]]$salt = New-Object byte[] 32
        [byte[]]$iv = New-Object byte[] 16
        $random = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $random.GetBytes($salt); $random.GetBytes($iv) } finally { $random.Dispose() }
    } else {
        [byte[]]$archive = [IO.File]::ReadAllBytes((Resolve-Path -LiteralPath $BackupPath).Path)
        if ($archive.Length -lt ($magic.Length + 96)) { throw 'Respaldo de firma incompleto.' }
        for ($i = 0; $i -lt $magic.Length; $i++) {
            if ($archive[$i] -ne $magic[$i]) { throw 'Formato de respaldo de firma no reconocido.' }
        }
        [byte[]]$salt = $archive[$magic.Length..($magic.Length + 31)]
        [byte[]]$iv = $archive[($magic.Length + 32)..($magic.Length + 47)]
    }
    $derivation = [Security.Cryptography.Rfc2898DeriveBytes]::new($password, $salt, 600000, [Security.Cryptography.HashAlgorithmName]::SHA256)
    try { [byte[]]$keys = $derivation.GetBytes(64) } finally { $derivation.Dispose() }
    [byte[]]$encryptionKey = $keys[0..31]
    [byte[]]$authenticationKey = $keys[32..63]
    $aes = [Security.Cryptography.Aes]::Create()
    $mac = [Security.Cryptography.HMACSHA256]::new($authenticationKey)
    try {
        $aes.KeySize = 256
        $aes.Mode = [Security.Cryptography.CipherMode]::CBC
        $aes.Padding = [Security.Cryptography.PaddingMode]::PKCS7
        $aes.Key = $encryptionKey
        $aes.IV = $iv
        if ($Mode -eq 'Export') {
            $transform = $aes.CreateEncryptor()
            try { [byte[]]$ciphertext = $transform.TransformFinalBlock($plain, 0, $plain.Length) } finally { $transform.Dispose() }
            [byte[]]$payload = Join-ByteArrays @($magic, $salt, $iv, $ciphertext)
            [byte[]]$signature = $mac.ComputeHash($payload)
            [byte[]]$output = Join-ByteArrays @($payload, $signature)
            $parent = Split-Path -Parent ([IO.Path]::GetFullPath($BackupPath))
            [IO.Directory]::CreateDirectory($parent) | Out-Null
            [IO.File]::WriteAllBytes([IO.Path]::GetFullPath($BackupPath), $output)
            Write-Host 'Respaldo de firma cifrado y autenticado creado.'
        } else {
            [byte[]]$payload = $archive[0..($archive.Length - 33)]
            [byte[]]$actual = $mac.ComputeHash($payload)
            $difference = 0
            for ($i = 0; $i -lt 32; $i++) { $difference = $difference -bor ($actual[$i] -bxor $archive[$archive.Length - 32 + $i]) }
            if ($difference -ne 0) { throw 'Contraseña incorrecta o respaldo alterado. No se escribió ninguna clave.' }
            [byte[]]$ciphertext = $archive[($magic.Length + 48)..($archive.Length - 33)]
            $transform = $aes.CreateDecryptor()
            try { [byte[]]$plain = $transform.TransformFinalBlock($ciphertext, 0, $ciphertext.Length) } finally { $transform.Dispose() }
            $expectedPath = Join-Path $PSScriptRoot '../signing/keystore.sha256'
            $hash = [Security.Cryptography.SHA256]::Create()
            try { $digest = ([BitConverter]::ToString($hash.ComputeHash($plain))).Replace('-', '').ToLowerInvariant() } finally { $hash.Dispose() }
            if ($digest -ne (Get-Content -LiteralPath $expectedPath -Raw).Trim()) { throw 'La clave restaurada no coincide con la clave del proyecto.' }
            if ((Test-Path -LiteralPath $KeyPath) -and !$Force) {
                $existing = (Get-FileHash -LiteralPath $KeyPath -Algorithm SHA256).Hash.ToLowerInvariant()
                if ($existing -eq $digest) { Write-Host 'La clave correcta ya está restaurada.'; return }
                throw 'Ya existe otra clave en el destino. No se reemplazó.'
            }
            [IO.Directory]::CreateDirectory((Split-Path -Parent ([IO.Path]::GetFullPath($KeyPath)))) | Out-Null
            [IO.File]::WriteAllBytes([IO.Path]::GetFullPath($KeyPath), $plain)
            Write-Host 'Firma original restaurada. Ya puedes compilar una actualización compatible.'
        }
    } finally { $aes.Dispose(); $mac.Dispose() }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    $password = $null
    foreach ($name in @('plain', 'keys', 'encryptionKey', 'authenticationKey')) {
        $value = Get-Variable -Name $name -ValueOnly -ErrorAction SilentlyContinue
        if ($value -is [byte[]]) { [Array]::Clear($value, 0, $value.Length) }
    }
}
