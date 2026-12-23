import struct,sys
class Blend:
    def __init__(self,path):
        d=open(path,'rb').read();self.d=d
        assert d[:7]==b'BLENDER'
        self.ptr=8 if d[7:8]==b'-' else 4
        self.ptr=8 if d[7:8]==b'-' else 4
        self.le=d[8:9]==b'v'
        p=12;self.blocks=[];self.sdna=None
        e='<' if self.le else '>'
        self.e=e
        while True:
            code=d[p:p+4];p+=4
            if code==b'ENDB':break
            size,old=struct.unpack(e+'iQ',d[p:p+12]);p+=12
            sdnanr,nr=struct.unpack(e+'ii',d[p:p+8]);p+=8
            self.blocks.append((code.rstrip(b'\0').decode('latin1'),size,old,sdnanr,nr,p))
            if code==b'DNA1':self.parse_dna(p,size)
            p+=size
        self.by_ptr={b[2]:b for b in self.blocks}
    def parse_dna(self,p,size):
        d=self.d;e=self.e
        assert d[p:p+4]==b'SDNA';p+=4
        assert d[p:p+4]==b'NAME';p+=4
        n,=struct.unpack(e+'i',d[p:p+4]);p+=4
        names=[]
        for i in range(n):
            q=d.index(b'\0',p);names.append(d[p:q].decode('latin1'));p=q+1
        p=(p+3)&~3
        assert d[p:p+4]==b'TYPE';p+=4
        n,=struct.unpack(e+'i',d[p:p+4]);p+=4
        types=[]
        for i in range(n):
            q=d.index(b'\0',p);types.append(d[p:q].decode('latin1'));p=q+1
        p=(p+3)&~3
        assert d[p:p+4]==b'TLEN';p+=4
        tlen=list(struct.unpack(e+'%dh'%n,d[p:p+2*n]));p+=2*n
        p=(p+3)&~3
        assert d[p:p+4]==b'STRC';p+=4
        n,=struct.unpack(e+'i',d[p:p+4]);p+=4
        structs=[]
        for i in range(n):
            t,nf=struct.unpack(e+'hh',d[p:p+4]);p+=4
            fields=[]
            for k in range(nf):
                ft,fn=struct.unpack(e+'hh',d[p:p+4]);p+=4
                fields.append((types[ft],names[fn],ft))
            structs.append((types[t],fields))
        self.types=types;self.tlen=tlen;self.structs=structs
        self.sidx={s[0]:i for i,s in enumerate(structs)}
        # compute offsets
        self.layout={}
        P=self.ptr
        for name,fields in structs:
            off=0;lay=[]
            for ft,fn,fti in fields:
                isptr=fn.startswith('*') or fn.startswith('(*')
                arr=1
                import re
                for m in re.findall(r'\[(\d+)\]',fn): arr*=int(m)
                base=re.sub(r'\[\d+\]','',fn).lstrip('*').strip('()')
                size=(P if isptr else tlen[fti])*arr
                lay.append((base,ft,isptr,arr,off,size,fn))
                off+=size
            self.layout[name]=(lay,off)
    def read_struct(self,sname,buf,off=0,depth=0):
        lay,size=self.layout[sname];e=self.e;out={}
        for base,ft,isptr,arr,o,sz,fn in lay:
            q=off+o
            if isptr:
                if arr==1: out[base]=struct.unpack(e+('Q' if self.ptr==8 else 'I'),buf[q:q+self.ptr])[0]
                else: out[base]=list(struct.unpack(e+('%dQ'%arr if self.ptr==8 else '%dI'%arr),buf[q:q+self.ptr*arr]))
            else:
                if ft in('char',):
                    raw=buf[q:q+sz]
                    out[base]=raw.split(b'\0')[0].decode('latin1') if arr>1 else raw[0]
                elif ft=='int': out[base]=struct.unpack(e+'%di'%arr,buf[q:q+4*arr]) if arr>1 else struct.unpack(e+'i',buf[q:q+4])[0]
                elif ft=='short': out[base]=struct.unpack(e+'%dh'%arr,buf[q:q+2*arr]) if arr>1 else struct.unpack(e+'h',buf[q:q+2])[0]
                elif ft=='float': out[base]=struct.unpack(e+'%df'%arr,buf[q:q+4*arr]) if arr>1 else struct.unpack(e+'f',buf[q:q+4])[0]
                elif ft in self.layout and depth<1 and arr==1: out[base]=self.read_struct(ft,buf,q,depth+1)
        return out
    def blocks_of(self,code):
        return [b for b in self.blocks if b[0]==code]
    def block_data(self,b): return self.d[b[5]:b[5]+b[1]]
    def struct_name(self,b): return self.structs[b[3]][0]
    def find(self,ptr):
        b=self.by_ptr.get(ptr)
        return b
    def read_id(self,b):
        return self.read_struct(self.struct_name(b),self.block_data(b))
