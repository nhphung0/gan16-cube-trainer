"""Rebuild the bilingual case library. No solver or network dependency."""
import json, heapq, itertools
from pathlib import Path
FACES = 'URFDLB'
BASE = ''.join(f * 9 for f in FACES)
X,Y,Z = (1,0,0),(0,1,0),(0,0,1)
def mul(v,n): return tuple(x*n for x in v)
def add(*a): return tuple(map(sum, zip(*a)))
def cross(a,b):
    x,y,z=a
    i,j,k=b
    return y*k-z*j,z*i-x*k,x*j-y*i
def dot(a,b): return sum(x*y for x,y in zip(a,b))
normals = [Y,X,Z,mul(Y,-1),mul(X,-1),mul(Z,-1)]
tiles=[]
for n in normals:
    right=X if n[1] else cross(Y,n)
    up=cross(n,right)
    for i in range(9):
        tiles.append((add(n,mul(right,i%3-1),mul(up,1-i//3)),n))

def build(f):
    axis=normals[FACES.index(dict(zip('MESxyz','LDFRUF')).get(f,f.upper()))]
    def rot(v): return add(cross(v,axis),mul(axis,dot(v,axis)))
    perm=[0]*54
    for i,(p,n) in enumerate(tiles):
        d=dot(p,axis)
        on=True if f in 'xyz' else d==0 if f in 'MES' else d>=0 if f.islower() else d==1
        perm[tiles.index((rot(p),rot(n))) if on else i]=i
    return perm
def compose(a,b): return [a[i] for i in b]
T={}
for f in FACES+FACES.lower()+'MESxyz':
    t=build(f)
    for suf in ['', '2', "'"]:
        T[f+suf]=t
        t=compose(t,build(f))
def inv(seq): return ' '.join(m if m.endswith('2') else m[0] if m.endswith("'") else m+"'" for m in seq.split()[::-1])
def run(seq,s=BASE):
    for m in seq.split(): s=''.join(s[i] for i in T[m])
    return s
def norm(s):
    return s.translate(str.maketrans(s[4::9],FACES))
def first2(s):
    return all(a==b for a,b,(p,n) in zip(s,BASE,tiles) if p[1]<1)
def orientations(s):
    for _ in range(4):
        yield s
        s=run('U',s)
def oll(s): return min(tuple(i for i,c in enumerate(t) if c=='U') for t in orientations(s))
def pll(s):
    return min(''.join(t[i] for i in ring).translate(str.maketrans('FRBL',faces)) for t in orientations(s) for faces in ['FRBL','RBLF','BLFR','LFRB'])
ring=[18,19,20,9,10,11,45,46,47,36,37,38]

def pos(s,group,c):
    for i,a in enumerate(s):
        if a==c and set(s[j] for j,t in enumerate(tiles) if t[0]==tiles[i][0])==set(group): return i
    raise AssertionError(group)
def pair(s): return pos(s,'DFR','D'),pos(s,'FR','F')
def f2l(s): return min(pair(t) for t in orientations(s))
def generate_pairs():
    # Each trigger preserves the cross and three non-target slots.
    steps=['U',"U'",'U2']+[f'{a} {u} {inv(a)}' for a in ['R',"F'"] for u in ['U',"U'",'U2']]
    seen=set()
    cases=set()
    q=[(0,'',BASE)]
    while q:
        _,seq,s=heapq.heappop(q)
        if pair(s) in seen: continue
        seen.add(pair(s))
        if seq and f2l(s) not in cases and f2l(s)!=f2l(BASE):
            cases.add(f2l(s))
            yield inv(seq)
        for t in steps:
            joined=(seq+' '+t).strip()
            heapq.heappush(q,(len(joined.split()),joined,run(t,s)))
pairs=list(generate_pairs())
print('F2L',len(pairs))
assert len(pairs)==41
oll_algs="""R U2 R2 F R F' U2 R' F R F'
F R U R' U' F' f R U R' U' f'
f R U R' U' f' U' F R U R' U' F'
f R U R' U' f' U F R U R' U' F'
r' U2 R U R' U r
r U2 R' U' R U' r'
r U R' U R U2 r'
r' U' R U' R' U2 r
R U R' U' R' F R2 U R' U' F'
R U R' U R' F R F' R U2 R'
r U R' U R' F R F' R U2 r'
M' R' U' R U' R' U2 R U' R r'
F U R U' R2 F' R U R U' R'
R' F R U R' F' R F U' F'
r' U' r R' U' R U r' U r
r U r' R U R' U' r U' r'
R U R' U R' F R F' U2 R' F R F'
r U R' U R U2 r2 U' R U' R' U2 r
r' R U R U R' U' r R2 F R F'
r U R' U' M2 U R U' R' U' M'
R U2 R' U' R U R' U' R U' R'
R U2 R2 U' R2 U' R2 U2 R
R2 D R' U2 R D' R' U2 R'
r U R' U' r' F R F'
F' r U R' U' r' F R
R U2 R' U' R U' R'
R U R' U R U2 R'
r U R' U' r' R U R U' R'
R U R' U' R U' R' F' U' F R U R'
F R' F R2 U' R' U' R U R' F2
R' U' F U R U' R' F' R
L U F' U' L' U L F L'
R U R' U' R' F R F'
R U R2 U' R' F R U R U' F'
R U2 R2 F R F' R U2 R'
L' U' L U' L' U L U L F' L' F
F R' F' R U R U' R'
R U R' U R U' R' U' R' F R F'
L F' L' U' L U F U' L'
R' F R U R' U' F' U R
R U R' U R U2 R' F R U R' U' F'
R' U' R U' R' U2 R F R U R' U' F'
F' U' L' U L F
F U R U' R' F'
F R U R' U' F'
R' U' R' F R F' U R
F' L' U' L U L' U' L U F
F R U R' U' R U R' U' F'
r U' r2 U r2 U r2 U' r
r' U r2 U' r2 U' r2 U r'
f R U R' U' R U R' U' f'
R U R' U R U' B U' B' R'
r' U' R U' R' U R U' R' U2 r
r U R' U R U' R' U R U2 r'
R' F R U R U' R2 F' R2 U' R' U R U R'
r' U' r U' R' U R U' R' U R r' U r
R U R' U' M' U R U' r'""".splitlines()
pll_algs=dict(line.split(' ',1) for line in """Aa x R' U R' D2 R U' R' D2 R2 x'
Ab x R2 D2 R U R' D2 R U' R x'
E x' R U' R' D R U R' D' R U R' D R U' R' D' x
F R' U' F' R U R' U' R' F R2 U' R' U' R U R' U R
Ga R2 U R' U R' U' R U' R2 D U' R' U R D'
Gb R' U' R U D' R2 U R' U R U' R U' R2 D
Gc R2 U' R U' R U R' U R2 D' U R U' R' D
Gd R U R' U' D R2 U' R U' R' U R' U R2 D'
H M2 U M2 U2 M2 U M2
Ja x R2 F R F' R U2 r' U r U2 x'
Jb R U R' F' R U R' U' R' F R2 U' R' U'
Na R U R' U R U R' F' R U R' U' R' F R2 U' R' U2 R U' R'
Nb R' U R U' R' F' U' F R U R' F R' F' R U' R
Ra R U' R' U' R U R D R' U' R D' R' U2 R'
Rb R2 F R U R U' R' F' R U2 R' U2 R
T R U R' U' R' F R2 U' R' U' R U R' F'
Ua R U' R U R U R U' R' U' R2
Ub R2 U R U R' U' R' U' R' U R'
V R' U R' U' R D' R' D R' U D' R2 U' R2 D R2
Y F R U' R' U' R U R' F' R U R' U' R' F R F'
Z M' U M2 U M2 U M' U2 M2""".splitlines())
def check(algs,feature):
    keys={}
    for label,seq in algs.items():
        state=norm(run(inv(seq)))
        key=feature(state)
        if not first2(state) or (feature==pll and state[:9]!='U'*9): print(label,'invalid')
        elif key in keys or key==feature(BASE): print(label,'duplicate',keys.get(key))
        else: keys[key]=label
    print(feature.__name__,len(keys))
    return len(keys)
assert check(dict(enumerate(oll_algs,1)),oll)==57
assert check(pll_algs,pll)==21
cases=[]
def chunks(seq):
    tokens=seq.split()
    known=[x.split() for x in ["R U R' U'","R' F R F'","R U2 R'","R U R'","F R U R' U' F'","R' U' R","R U' R'","F' U F","F' U' F"]]
    out=[]
    while tokens:
        count=next((len(t) for t in known if tokens[:len(t)]==t),0)
        if not count:
            count=next((i for i in range(1,4) if any(tokens[i:i+len(t)]==t for t in known)),3)
        out.append(' '.join(tokens[:count]))
        tokens=tokens[count:]
    return out
def put(cat,name,seq,vi,en,title=None):
    setup=inv(seq)
    assert run(seq,run(setup))==BASE
    cases.append(dict(id=cat+'-'+str(1+sum(a['category']==cat for a in cases)),category=cat,name=name,
                      english=title or name,moves=seq,triggers=chunks(seq),setupMoves=setup,tip=vi,tipEn=en))
put('LBL','Dấu cộng tầng 1','F2','Cạnh DF đang ở UF. Căn màu bên trùng tâm F rồi xoay nửa vòng.','Match the UF side sticker to the front center, then turn twice.','First cross')
put('LBL','Góc tầng 1',"R U R' U'",'Tìm góc có đủ ba màu của ô DFR. Đặt nó trên khe trước phải.','Locate the DFR corner above the front-right slot.','First corner')
put('LBL','Cạnh tầng 2',"U R U' R' U' F' U F",'Cạnh UF không có màu U và cần đi sang phải.','The UF edge has no U sticker and belongs on the right.','Middle edge')
put('LBL','Dấu cộng vàng',oll_algs[44],'Giữ đường ngang trên mặt U. Cầm tâm vàng ở trên nếu tập mặt vàng.','Hold the U line horizontally with yellow on top.','Yellow cross')
put('LBL','Mặt vàng',oll_algs[26],'Đặt góc có màu U hướng lên ở trước trái.','Place the oriented corner at front left.','Yellow face')
put('LBL','Hoán vị góc',pll_algs['T'],'Tìm cặp góc cùng màu ở bên trái.','Find the matching headlights on the left.','Permute corners')
put('LBL','Hoán vị cạnh',pll_algs['Ua'],'Giữ hàng cùng màu ở phía sau. Ba cạnh còn lại cần đổi chỗ.','Hold the solved bar at the back. Cycle the remaining edges.','Permute edges')

def tile_name(i):
    p=tiles[i][0]
    return ''.join(f for f,n in zip(FACES,normals) if dot(p,n)==1)+' → '+FACES[i//9]
for i,seq in enumerate(pairs,1):
    state=run(inv(seq))
    ci,ei=pair(state)
    c,e=map(tile_name,(ci,ei))
    if tiles[ci][0][1]<1: group=('Góc trong khe','Corner in slot')
    elif tiles[ei][0][1]<1: group=('Cạnh trong khe','Edge in slot')
    elif ci<9: group=('Màu đáy hướng lên','Bottom facing up')
    elif i<=4: group=('Chèn trực tiếp','Direct insert')
    else: group=('Ghép ở tầng trên','Pair on top')
    put('F2L',f'F2L · {i:02} · {group[0]}',seq,
        'Nhìn màu đáy của góc và màu trước của cạnh. Ghép chúng ở khe trước phải.',
        'Read the bottom sticker of the corner and the front sticker of the edge. Pair them at the front right.',
        f'F2L · {i:02} · {group[1]}')
def add_oll(cat,i):
    seq=oll_algs[i-1]
    s=norm(run(inv(seq)))
    put(cat,f'OLL {i:02}',seq,'So ô màu U trên đỉnh và bốn hàng sườn của sơ đồ.',
        'Match the U stickers on top and the four side strips of the diagram.')
def add_pll(cat,key):
    seq=pll_algs[key]
    s=norm(run(inv(seq)))
    rows=' · '.join(f+' '+s[FACES.index(f)*9:][:3] for f in 'FRBL')
    put(cat,'PLL '+key,seq,'So hàng trên với màu tâm các mặt  '+rows,'Match top rows to center colors  '+rows)
for i in [45,44,2,21,22,23,24,25,26,27]: add_oll('2-OLL',i)
for key in ['T','Y','Ua','Ub','H','Z']: add_pll('2-PLL',key)
for i in range(1,58): add_oll('OLL',i)
for key in pll_algs: add_pll('PLL',key)
# Four corner stickers on U plus both side stickers at every corner.
# Quotient by setup AUF and final AUF. Edge stickers are deliberately ignored.
corners=[0,2,6,8]+[i for i in ring if i%3!=1]
def cmll(s):
    return min(''.join(t[i] for i in corners).translate(str.maketrans('FRBL',faces))
               for t in orientations(s) for faces in ['FRBL','RBLF','BLFR','LFRB'])
def blocks(s):
    return all(s[i]==BASE[i] for i,(p,_) in enumerate(tiles) if p[1]<1 and p[0])
def family(s):
    return min(tuple(i for i in corners if t[i]=='U') for t in orientations(s))
groups={family(BASE):'O'}
for i,key in zip(range(21,28), ['H','Pi','U','T','L','Anti-Sune','Sune']):
    groups[family(run(inv(oll_algs[i-1])))]=key
assert len(groups)==8
def cmll_put(cat,label,seq):
    s=run(inv(seq))
    assert blocks(s) and s[4::9]==FACES
    put(cat,label,seq,'So bốn góc U và hai đầu các hàng bên. Giữ nguyên hai khối trái, phải.',
        'Read the U corners and the ends of the side rows. Preserve both blocks.')
for i in range(21,28):
    seq=oll_algs[i-1]
    cmll_put('2-CMLL','CMLL · '+groups[family(run(inv(seq)))],seq)
for k in ['T','Y']:
    cmll_put('2-CMLL','CMLL · PLL '+k,pll_algs[k])
# Generate one recognition algorithm per class from block-preserving triggers.
# Prefer the shortest representative among the candidates (not claimed optimal).
def reduce_seq(seq):
    result=[]
    for m in seq.split():
        q=TURNS.index(m[1:])+1
        if result and result[-1][0]==m[0]:
            q=(q+TURNS.index(result.pop()[1:])+1)%4
        if q: result.append(m[0]+TURNS[q-1])
    return ' '.join(result)
TURNS=['','2',"'"]
best={}
for o in ['']+oll_algs:
    for u in ['','U',"U'",'U2']:
        for p in ['',pll_algs['T'],pll_algs['Y']]:
            seq=reduce_seq(' '.join([o,u,p]))
            s=run(inv(seq))
            if not blocks(s) or s[4::9]!=FACES: continue
            k=cmll(s)
            if k==cmll(BASE): continue
            if k not in best or len(seq.split())<len(best[k].split()): best[k]=seq
assert len(best)==42, len(best)
for g in groups.values():
    seqs=[seq for seq in best.values() if groups[family(run(inv(seq)))]==g]
    for j,seq in enumerate(seqs,1):
        cmll_put('CMLL',f'CMLL · {g} {j:02}',seq)
for i,seq in enumerate(["M' U M U'","M U' M' U","M2 U2 M2 U2","M2 U M2 U2 M2 U M2",
                        "M' U2 M U2","M U2 M' U2","M2 U' M2 U","M U M' U'"],1):
    state=run(inv(seq))
    assert blocks(state) and state[4::9]==FACES
    put('LSE',f'LSE · {i:02}',seq,'Quan sát hướng sáu cạnh. M quay như mặt L, chỉ xoay lớp giữa.',
        'Track the six edges. M turns the middle slice in the same direction as L.')
for cat in ['CMLL','2-CMLL','LSE']:
    sample=[a for a in cases if a['category']==cat]
    keys=set()
    for a in sample:
        s=run(a['setupMoves'])
        key=cmll(s) if cat!='LSE' else min(orientations(s))
        assert key not in keys, a['name']
        keys.add(key)
    print(cat,len(keys))
for label,seq in [('FB · DL','L2'),('FB · FL',"L' U' L"),('SB · DR','R2'),('SB · FR',"R U R'")]:
    put('BLOCK',label,seq,'Khớp viên đáy và cặp cạnh góc của khối 1×2×3.','Match the anchor and edge-corner pair of the block.')
alternates={'PLL Ua':"M2 U M U2 M' U M2", 'PLL Ub':"M2 U' M U2 M' U' M2",
            'PLL H':"R2 U2 R U2 R2 U2 R2 U2 R U2 R2"}
for case in cases:
    if case['name'] in alternates:
        alt=alternates[case['name']]
        assert run(alt,run(case['setupMoves']))==BASE
        case['alts']=[alt]
target=Path('app/src/main/assets/algorithms.json')
target.parent.mkdir(parents=True,exist_ok=True)
target.write_text(json.dumps(cases,ensure_ascii=False,indent=2)+'\n',encoding='utf8')
print(len(cases),'cases')
