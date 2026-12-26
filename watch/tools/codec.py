"""Compression of map cells, without loss. The watch side is app/source/Unpacker.mc.

A cell is a stream of bits, highest bit first:
  per feature  1 bit: 1 = same kind as the one before, otherwise 0 and 5 bits with the kind (END closes the cell);
               3 bits s and s bits r: the feature has (1 << s) + r points; 9 bits x and 9 bits y of the first point
  per point    a Huffman code of at most BITS bits for the step from the point before it. The most common steps have a
               code of their own, which the watch reads quickly. The others share a code with the steps whose distances in
               x and y have as many bits, followed by, for x and then y, the bits below the highest one and 1 bit that is
               set when it goes left or up (nothing for a distance of 0).
After END the stream continues at the next whole byte with the labels, as described in pack.py.

The codes are the same for every department and are part of the watch app: tools/steps.json, made by `pack.py --train`.
There is one table for areas, one for contour lines and one for other lines. A table is a list of [code length, a, b] in the
order of the codes, where a, b is a step, or 1000 + bits of x, bits of y. After a change of it every map must be packed again.
"""
import base64, collections, heapq, json, os
BITS=11; END=31; COMMON=1200; FILE=os.path.join(os.path.dirname(os.path.abspath(__file__)),"steps.json")
def group(k): return 0 if k<8 else 1 if k<10 else 2
def lengths(freq):
    """Huffman code lengths, never longer than BITS (package-merge)."""
    items=sorted((f,(s,)) for s,f in freq.items()); prev=[]
    for _ in range(BITS):
        last=list(heapq.merge(items,prev,key=lambda t:t[0]))
        prev=[(last[i][0]+last[i+1][0],last[i][1]+last[i+1][1]) for i in range(0,len(last)-1,2)]
    n=collections.Counter()
    for _,s in last[:2*len(items)-2]: n.update(s)
    return n
def train(cells):
    f=[collections.Counter() for _ in range(3)]; out=[]
    for fs in cells:
        for k,p in fs: f[group(k)].update(zip(map(int.__sub__,p[2::2],p[0::2]),map(int.__sub__,p[3::2],p[1::2])))
    for c in f:
        q=collections.Counter({(1000+a,b):1 for a in range(10) for b in range(10) if a+b}); n=0
        for (a,b),v in c.most_common():
            if n<COMMON and abs(a)<100 and abs(b)<100: q[a,b]+=v; n+=1
            else: q[1000+abs(a).bit_length(),abs(b).bit_length()]+=v
        l=lengths(q); out.append([[l[s],*s] for s in sorted(l,key=lambda s:(l[s],s))])
    json.dump(out,open(FILE,"w"),separators=(",",":"))
def load():
    """Per table a dictionary from step or class to (code, length)."""
    out=[]
    for t in json.load(open(FILE)):
        d={}; c=0; last=0
        for l,a,b in t: c<<=l-last; last=l; d[a,b]=(c,l); c+=1
        out.append(d)
    return out
def watch_tables():
    """For the watch, per table: u16 number of codes of each length 1..BITS, then 2 bytes per code: a + 128, b + 128 or 240 + a, b."""
    out=[]
    for t in json.load(open(FILE)):
        n=collections.Counter(l for l,_,_ in t); b=b"".join(n[i].to_bytes(2,"little") for i in range(1,BITS+1))
        out.append(base64.b64encode(b+b"".join(bytes((a-760,v) if a>=1000 else (a+128,v+128)) for _,a,v in t)).decode())
    return out
def encode(fs,labels,ts):
    parts=[]; last=-1
    for k,p in fs:
        acc=1               # a leading 1 keeps the zeros at the start
        if k==last: acc=acc<<1|1
        else: acc=acc<<6|k; last=k
        n=len(p)//2; s=n.bit_length()-1; x,y=p[0],p[1]; acc=((acc<<3|s)<<s|(n-(1<<s)))<<18|x<<9|y; t=ts[group(k)]
        for i in range(2,len(p),2):
            a=p[i]-x; b=p[i+1]-y; x+=a; y+=b
            q=t.get((a,b))
            if q: acc=acc<<q[1]|q[0]; continue
            na=abs(a).bit_length(); nb=abs(b).bit_length(); q=t[1000+na,nb]; acc=acc<<q[1]|q[0]
            if na: acc=(acc<<(na-1)|(abs(a)-(1<<(na-1))))<<1|(a<0)
            if nb: acc=(acc<<(nb-1)|(abs(b)-(1<<(nb-1))))<<1|(b<0)
        parts.append(bin(acc)[3:])
    b="".join(parts)+"0"+format(END,"05b"); b+="0"*(-len(b)%8)
    return int(b,2).to_bytes(len(b)//8,"big")+labels
def decode(b,ts):
    """The same work as on the watch. Returns the features and the labels."""
    look=[{(l,c):s for s,(c,l) in t.items()} for t in ts]; s=bin(int.from_bytes(b"\1"+b,"big"))[3:]; i=0; k=-1; out=[]
    def take(n):
        nonlocal i
        i+=n; return int(s[i-n:i],2) if n else 0
    def rest(n):
        if n==0: return 0
        v=1<<(n-1)|take(n-1); return -v if take(1) else v
    while True:
        if not take(1):
            k=take(5)
            if k==END: return out,b[(i+7)//8:]
        z=take(3); n=(1<<z)+take(z); p=[take(9),take(9)]; t=look[group(k)]
        for _ in range(n-1):
            l=1
            while (l,int(s[i:i+l],2)) not in t: l+=1
            u,v=t[l,take(l)]
            if u>=1000: u=rest(u-1000); v=rest(v)
            p+=[p[-2]+u,p[-1]+v]
        out.append((k,p))
