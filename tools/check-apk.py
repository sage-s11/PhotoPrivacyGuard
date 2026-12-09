"""Check expected native architectures and ELF64 16 KiB segment alignment."""
import sys, zipfile, struct
with zipfile.ZipFile(sys.argv[1]) as z:
    assert z.testzip() is None
    files=[n for n in z.namelist() if n.startswith('lib/') and n.endswith('.so')]
    abis={n.split('/')[1] for n in files}
    assert abis=={'arm64-v8a','armeabi-v7a'}, abis
    for abi in abis:
        assert any(n.startswith('lib/'+abi+'/') and n.endswith('/libtesseract.so') for n in files),abi
    for n in files:
        if '/arm64-v8a/' not in n: continue
        b=z.read(n); assert b[:6]==b'\x7fELF\x02\x01',n
        off=struct.unpack_from('<Q',b,32)[0]; size,count=struct.unpack_from('<HH',b,54)
        for i in range(count):
            p=off+i*size
            if struct.unpack_from('<I',b,p)[0]==1:
                align=struct.unpack_from('<Q',b,p+48)[0]
                assert align>=16384,(n,align)
    assert 'assets/tessdata/eng.traineddata' in z.namelist()
print('APK checks passed: ARM64, ARMv7, 64-bit ELF alignment, bundled OCR model')
