// Local staging only. No network, repository writes or publication commands.
import { createCipheriv, createDecipheriv, createHash, randomBytes, randomInt, pbkdf2Sync } from 'node:crypto'
import { readFileSync, writeFileSync, mkdirSync, realpathSync, existsSync, lstatSync } from 'node:fs'
import { dirname, join, resolve, sep } from 'node:path'
import { fileURLToPath } from 'node:url'
import assert from 'node:assert/strict'

const root = fileURLToPath(new URL('../', import.meta.url))
const id = join(root, 'assets/beta-id.txt')
const sha = bytes => createHash('sha256').update(bytes).digest('hex')
const letters = 'ABCDEFGHIJKLMNOP'
const [action, name, arg] = process.argv.slice(2)
assert(name && ['init','pair','pack','verify'].includes(action), 'init KEY | pair KEY | pack KEY NOTE | verify KEY VERSION')
const filename = resolve(name)
assert(!filename.startsWith(root), 'Use a private directory outside the repository')
if (action === 'init') mkdirSync(dirname(filename), { recursive:true, mode:0o700 })
assert(!(realpathSync(dirname(filename))+sep).startsWith(root), 'Key must be outside repository')
if (action === 'init') {
    assert(!existsSync(id), 'A fingerprint already exists. Back up the previous key before changing it.')
    const key = randomBytes(16)
    const code = Array.from(key.toString('hex'), c => letters[parseInt(c,16)]).join('')
    writeFileSync(filename, code.match(/.{4}/g).join('-')+'\n', { flag:'wx', mode:0o600 })
    writeFileSync(id, sha(key)+'\n', { flag:'wx' })
    console.log('Private code created. Only the public fingerprint belongs in assets.')
    process.exit(0)
}
const stat = lstatSync(filename)
assert(stat.isFile() && !(stat.mode & 0o077), 'Use a private 0600 file')
const code = readFileSync(filename,'ascii').trim().replaceAll('-','')
assert(/^[A-P]{32}$/.test(code), 'Invalid activation file')
const key = Buffer.from(Array.from(code, c => letters.indexOf(c).toString(16)).join(''), 'hex')
assert(sha(key) === readFileSync(id,'ascii').trim(), 'Wrong activation file')
const aad = path => Buffer.from('BiliBerry-Beta/1:'+path)
function seal(path, bytes, secret=key) {
    const iv = randomBytes(12)
    const cipher = createCipheriv('aes-128-gcm', secret, iv)
    cipher.setAAD(aad(path))
    return Buffer.concat([iv,cipher.update(bytes),cipher.final(),cipher.getAuthTag()])
}
function open(path, bytes) {
    const cipher = createDecipheriv('aes-128-gcm', key, bytes.subarray(0,12))
    cipher.setAAD(aad(path))
    cipher.setAuthTag(bytes.subarray(-16))
    return Buffer.concat([cipher.update(bytes.subarray(12,-16)),cipher.final()])
}
// Private, out-of-band enrollment. This file never enters an OTA or install directory.
if(action==='pair'){
    const folder=dirname(filename)
    const alphabet='ABCDEFGHJKLMNPQRSTUVWXYZ'
    const pin=Array.from({length:8},()=>alphabet[randomInt(alphabet.length)]).join('')
    const salt=randomBytes(16)
    const wrappingKey=pbkdf2Sync(pin,salt,600000,16,'sha256')
    const envelope=seal('pair/1',key,wrappingKey)
    const pass=join(folder,'BiliBerry-PIN.txt'), card=join(folder,'BiliBerry.pair')
    assert(!existsSync(card) && !existsSync(pass),'Existing pairing files. Move them aside first.')
    writeFileSync(pass,pin+'\n',{flag:'wx',mode:0o600})
    writeFileSync(card,Buffer.concat([salt,envelope]),{flag:'wx',mode:0o600})
    console.log('Private BiliBerry.pair and BiliBerry-PIN.txt created beside the key.')
    process.exit(0)
}
// The approved stable package must be byte-for-byte the one that was tested.
const plain = join(root,'build/ota')
const manifest = readFileSync(join(plain,'latest.txt'))
const [magic,version,...lines] = manifest.toString('ascii').trimEnd().split('\n')
assert(magic==='BiliBerry/1' && /^\d{1,3}\.\d{1,3}\.\d{1,3}$/.test(version) && lines.length>=2 && lines.length<=17)
const dest = join(root,'build/beta-ota',version)
const prefix = 'beta/v'+version+'/'
const packing = action==='pack'
if(packing) {
    assert(arg && arg.length<=48 && !/[\x00-\x1f\x7f]/.test(arg), 'Provide a single short changelog line')
    mkdirSync(join(dest,'beta'),{recursive:true})
    mkdirSync(join(dest,prefix))
} else assert(version===arg,'Candidate version differs from the staged release')
function stage(path, bytes) {
    const file=join(dest,path)
    if(packing)writeFileSync(file,seal(path,bytes),{flag:'wx'})
    const restored=open(path,readFileSync(file))
    assert(restored.equals(bytes),'Candidate changed: '+path)
}
for(const [i,line] of lines.entries()) {
    const file = i===lines.length-1?'BiliBerry.jad':'BiliBerry'+(i?'-'+i:'')+'.cod'
    const bytes = readFileSync(join(plain,'v'+version,file))
    assert(bytes.length+' '+sha(bytes)===line,'Stale file: '+file)
    assert(bytes.equals(readFileSync(join(root,'build/install/BiliBerry-'+version,file))), 'Installer differs: '+file)
    stage(prefix+file+'.enc',bytes)
}
const pointer='beta.bin'
if(packing)stage(pointer,Buffer.concat([Buffer.from(arg+'\n'),manifest]))
else {
    const payload=open(pointer,readFileSync(join(dest,pointer)))
    const split=payload.indexOf(10)
    assert(split>0 && payload.subarray(split+1).equals(manifest),'Manifest differs from the tested candidate')
}
console.log('Checked',version,lines.length,'files. Manifest SHA-256',sha(manifest))
console.log('Local beta folder:',dest)
