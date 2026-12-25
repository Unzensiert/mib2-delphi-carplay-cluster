import sys, struct, stat
d = open(sys.argv[1], 'rb').read()
pos = 0
while True:
    o = d.find(b'imagefs', pos)
    if o < 0: break
    pos = o + 1
    if o + 7 >= len(d): break
    flags = d[o+7]
    try:
        image_size, hdr_dir_size, dir_offset = struct.unpack_from('<III', d, o+8)
    except struct.error:
        continue
    if not (0 < hdr_dir_size < image_size <= len(d) - o + 64 and dir_offset < hdr_dir_size): continue
    print('# image at', o, 'size', image_size, 'dirsize', hdr_dir_size, 'diroff', dir_offset)
    p = o + dir_offset
    end = o + hdr_dir_size
    while p < end:
        size, ext = struct.unpack_from('<HH', d, p)
        if size == 0: break
        ino, mode, gid, uid, mtime = struct.unpack_from('<IIIII', d, p+4)
        body = d[p+24:p+size]
        if stat.S_ISREG(mode):
            off, sz = struct.unpack_from('<II', body, 0); name = body[8:].split(b'\0')[0]
            print('F %o %8d %s' % (mode & 0o7777, sz, name.decode('latin-1')))
        elif stat.S_ISDIR(mode):
            print('D %s' % body.split(b'\0')[0].decode('latin-1'))
        elif stat.S_ISLNK(mode):
            so, ss = struct.unpack_from('<HH', body, 0); rest = body[4:]
            name = rest.split(b'\0')[0]; tgt = d[p+24+so:p+24+so+ss]
            print('L %s -> %s' % (name.decode('latin-1'), tgt.decode('latin-1')))
        else:
            print('? %o %s' % (mode, body[8:].split(b'\0')[0]))
        p += size
