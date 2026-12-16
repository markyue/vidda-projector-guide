// Midnight sound. Original procedural artwork, distributed under this repository's MIT license.
// The program writes 1920x1080 RGB frames to stdout. See make_ambient.sh for encoding.
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <future>
#include <vector>
using namespace std;
constexpr int W=1920,H=1080,shore=770,frames=20*24;
constexpr float tau=6.28318530718f;
struct RGB {
    float r=0,g=0,b=0;
    RGB operator+(RGB v)const{return {r+v.r,g+v.g,b+v.b};}
    RGB operator-(RGB v)const{return {r-v.r,g-v.g,b-v.b};}
    RGB operator*(float s)const{return {r*s,g*s,b*s};}
    RGB operator*(RGB v)const{return {r*v.r,g*v.g,b*v.b};}
    void operator+=(RGB v){*this=*this+v;}
};
struct P{float x,y;};
template<class T>T lerp2(T a,T b,float t){return a+(b-a)*t;}
float sat(float x){return min(1.f,max(0.f,x));}
float curve(float t){return t*t*(3-2*t);}
float step(float a,float b,float t){return curve(sat((t-a)/(b-a)));}
float sq(float x){return x*x;}
float bell(float x){return expf(-x*x);}
float randomAt(int x,int y){
    uint32_t h=uint32_t(x)*0x9e3779b9u+uint32_t(y)*0x6d2b79f5u+0x3ade68b7u;
    h^=h>>16;h*=0x7feb352du;h^=h>>15;h*=0x846ca68bu;h^=h>>16;
    return float(h>>8)*(1.f/16777216);
}
float noise(float x,float y){
    int i=floorf(x),j=floorf(y);float u=curve(x-i),v=curve(y-j);
    return lerp2(lerp2(randomAt(i,j),randomAt(i+1,j),u),lerp2(randomAt(i,j+1),randomAt(i+1,j+1),u),v);
}
float fbm(float x,float y,int octaves=6){
    float a=0.55f,h=0;
    for(int k=0;k<octaves;++k){
        h+=(noise(x,y)*2-1)*a;
        float tmp=1.63f*x-1.27f*y;
        y=1.27f*x+1.63f*y+3.7f;x=tmp;a*=.51f;
    }
    return h;
}
struct Basin {
    RGB base;
    float sky=1;
    int mirror=0;
};
vector<Basin> land(W*H);
void sky(){
    for(int y=0;y<shore;++y)for(int x=0;x<W;++x){
        float u=float(x)/W,v=float(y)/shore;
        float n=fbm(x*.0028f,y*.0042f);
        float band=bell((x+1.35f*y-1620+85*n)/330);
        float cloud=fbm(x*.009f,y*.012f);
        RGB c=lerp2(RGB{4,10,30},RGB{27,68,112},powf(v,1.72f));
        c+=RGB{19,13,34}*((.41f+n+.36f*cloud)*band);
        c+=RGB{3,4,8}*(n+.5f*cloud);
        c+=RGB{58,69,69}*(bell((v-.957f)/.18f)*(.79f+.21f*n));
        c+=RGB{103,49,35}*(bell((v-.948f)/.089f)*bell((u-.56f)/.31f));
        float cloudBank=step(.09f,.6f,fbm(x*.0027f,y*.028f)+v*.12f)*step(.56f,1.f,v);
        c+=RGB{18,14,24}*cloudBank;
        land[y*W+x].base=c;
    }
    for(int i=0;i<4950;i++){
        float px=randomAt(i,50)*W,py=randomAt(i,51)*shore;
        if(i>2560&&fabsf(px+1.35f*py-1620)>randomAt(i,55)*470)continue;
        float shine=powf(randomAt(i,52),7);
        float a=(.08f+shine*.77f)*step(.95f,.4f,py/shore);
        if(i>2560)a*=.35f;
        RGB star=lerp2(RGB{146,194,255},RGB{255,232,199},randomAt(i,53))*a;
        float r=.4f+shine*.83f;
        int halo=shine>.62f?13:4;
        for(int y=max(0,int(py)-halo);y<min(shore,int(py)+halo);y++)
            for(int x=max(0,int(px)-halo);x<min(W,int(px)+halo);x++){
                float d=sq(x-px)+sq(y-py);
                land[y*W+x].base+=star*(expf(-d/(r*r))+.065f*shine*expf(-d/25));
            }
    }
}
// Height fields are projected back to front. Each visible ridge has its own
// erosion, rock normal and snow line. This data is shared by all frames.
float elevation(int layer,float x,float z){
    float tx=x+z*.32f;
    float u=tx/W;
    float valley=bell((u-.556f)*4.9f);
    float shape=0;
    if(layer==0)shape=554+93*valley-54*bell((u-.625f)*18);
    if(layer==1)shape=626+114*valley-137*bell((u-.255f)*13)-106*bell((u-.758f)*15);
    if(layer==2)shape=661+115*valley-134*bell((u-.046f)*11)-131*bell((u-.932f)*10);
    if(layer==3)shape=701+129*valley-94*bell((u-.092f)*7)-56*bell((u-.926f)*12);
    if(layer==4)shape=718+148*valley+104*bell((u-.346f)*7)+44*bell((u-.805f)*9);
    float fx=tx*.0052f+layer*21.26f,fy=z*.0047f+layer*9.5f;
    float gain=layer==0?65:layer==1?86:layer==2?70:37;
    float offset=fbm(fx,fy,4)*.33f;
    fx+=offset;fy-=offset;
    float rough=0,mag=1;
    for(int k=0;k<8;k++){
        rough+=(fabsf(2*noise(fx,fy)-1)-.25f)*mag;
        float tmp=1.86f*fx-.81f*fy;
        fy=.81f*fx+1.86f*fy+4.2f;fx=tmp;mag*=.527f;
    }
    return shape+rough*gain+z*.78f;
}
void mountain(int layer){
    int water=shore-31+7*layer;
    vector<float> last(W+1),row(W+1);
    vector<int> top(W,water);
    for(int x=0;x<=W;++x)last[x]=elevation(layer,x,0);
    for(int z=1;z<435;z++){
        for(int x=0;x<=W;++x)row[x]=elevation(layer,x,z);
        for(int x=0;x<W;++x){
            int start=int(last[x]),end=min(int(row[x]),water);
            if(start>=end)continue;
            top[x]=min(top[x],start);
            float dx=.5f*(last[x+1]-last[x]+row[x+1]-row[x]);
            float dy=row[x]-last[x];
            float light=sat(.25f+(x<W*.536f?dx:-dx)*.57f/sqrtf(1+dx*dx+dy*dy)+dy*.09f);
            float frost=step(690.f-layer*28,474.f-layer*14,start+dx*20+fbm(x*.05f,z*.023f,3)*105);
            frost*=step(.55f,1.1f,light+dy*.24f);
            if(layer>=3)frost=0;
            float haze=layer==0?.49f:layer==1?.24f:layer==2?.11f:layer==3?.048f:0;
            haze+=.13f*step(604,water,start)*float(4-layer)/4;
            RGB rock=RGB{4,11,25}+RGB{14,30,44}*light;
            if(layer>=3)rock=RGB{3,8,16}+RGB{4,11,14}*light;
            RGB snow=lerp2(RGB{37,75,108},RGB{145,203,223},light);
            RGB col=lerp2(lerp2(rock,snow,frost),RGB{69,120,146},haze);
            col+=RGB{94,49,46}*(haze*bell((x-1040.f)/455)*bell((start-704.f)/71));
            for(int y=start;y<end;y++)land[y*W+x]={col,.0f,0};
        }
        swap(row,last);
    }
    for(int x=0;x<W;++x){
        if(top[x]>=water)continue;
        if(layer>=3 && randomAt(x,layer)>.42f){
            int h=int((3+powf(randomAt(x,layer+80),2)*20)*(layer==4?1:.48f));
            for(int y=1;y<=h;++y){
                int w=int((h-y)*.21f*randomAt(x,y+7));
                for(int k=max(0,x-w);k<=min(W-1,x+w);++k){
                    land[(top[x]-y)*W+k]={layer==4?RGB{3,8,17}:RGB{7,16,30},0,0};
                }
            }
        }
    }
}
void lake(){
    for(int y=0;y<H-shore+31;y++)for(int x=0;x<W;x++){
        Basin &b=land[(y+shore-31)*W+x];
        if(b.sky==0)continue;
        float depth=y/340.f;
        float n=fbm(x*.015f,y*.59f,3);
        int row=clamp(int(shore-37-y*1.27f+n*(5+depth*96)),0,shore-40);
        b.mirror=row*W+x;
        b.base=RGB{2,8,17}+RGB{6,13,17}*(n*.6f+.14f);
        b.sky=.35f+(.9f-depth)*.25f+n*.125f;
    }
}
constexpr int Q=W/2,R=390;
using Image=vector<RGB>;
void blur(const Image &src,Image &tmp,Image &out,int radius){
    float inv=1.f/(1+2*radius);
    for(int y=0;y<R;y++){
        RGB sum=src[y*Q]*float(radius);
        for(int i=0;i<=radius;++i)sum+=src[y*Q+i];
        for(int x=0;x<Q;x++){
            out[y*Q+x]=sum*inv;
            sum+=src[y*Q+min(x+radius+1,Q-1)]-src[y*Q+max(0,x-radius)];
        }
    }
    for(int x=0;x<Q;x++)tmp[x]=out[x]*float(radius);
    for(int y=0;y<=radius;y++)for(int x=0;x<Q;x++)tmp[x]+=out[y*Q+x];
    for(int y=1;y<R;y++)for(int x=0;x<Q;x++)
        tmp[y*Q+x]=tmp[(y-1)*Q+x]+(out[min(R-1,y+radius)*Q+x]-out[max(0,y-radius-1)*Q+x]);
    for(int i=0;i<Q*R;i++)out[i]=tmp[i]*inv;
}
float spline(float a,float b,float c,float d,float t){
    return b+.5f*t*((c-a)+t*((2*a-5*b+4*c-d)+t*(-a+3*b-3*c+d)));
}
const P arc[]={{-260,68},{-50,109},{140,213},{244,251},{298,264},{316,275},{261,272},{254,296},{351,302},{482,218},{584,152},{683,142},{790,172},{839,177},{803,153},{763,127},{834,82},{988,-40},{1135,-54}};
const P farArc[]={{-215,238},{-89,232},{133,267},{239,290},{367,310},{516,299},{614,259},{726,241},{785,243},{832,222},{921,194},{1090,182},{1280,190}};
const P highArc[]={{-190,-22},{-76,8},{96,69},{196,138},{301,202},{362,214},{433,206},{568,154},{680,61},{761,-22},{922,-111}};
template<size_t N>void curtain(Image &image,const P (&path)[N],float phase,float intensity,float height,float seed){
    array<RGB,640> ray;
    for(int i=0;i<int(ray.size());i++){
        float h=(i-104)/height;
        float green=step(-.14f,.075f,h)*expf(-max(0.f,h)*2.6f);
        float violet=step(.02f,.54f,h)*expf(-sq((h-.62f)*1.68f));
        ray[i]=RGB{20,184,103}*green+RGB{51,22,114}*(violet*.68f);
    }
    float a=cosf(phase),b=sinf(phase);
    for(int k=1;k<int(N)-2;k++){
        P p=path[k-1],q=path[k],r=path[k+1],s=path[k+2];
        int n=int(hypotf(r.x-q.x,r.y-q.y)*4)+8;
        for(int j=0;j<n;j++){
            float t=float(j)/n,m=k+t+seed;
            float x=spline(p.x,q.x,r.x,s.x,t);
            float y=spline(p.y,q.y,r.y,s.y,t);
            x+=32*fbm(m*.75f+.27f*b,a*.24f+seed,5)+9*sinf(m*2.41f+phase);
            y+=31*fbm(m*1.37f+.21f*a,b*.22f-seed,5)+12*sinf(1.63f*m+phase);
            int u=floorf(x);
            if(u<0 || u>=Q-1)continue;
            float dim=.62f+.5f*fbm(m*1.87f+.31f*b,a*.29f+seed,5)+.22f*sinf(m*1.84f+phase);
            float beam=.85f+.57f*fbm(m*13.53f+.73f*a,b*.63f+seed,5)+.26f*noise(m*79+.55f*b,a*.34f);
            float flux=sat(dim)*beam*intensity*.23f;
            float frac=x-u;
            int end=min(R-1,int(y+104));
            for(int v=max(0,int(y)-529);v<=end;v++){
                RGB pulse=ray[int(y+104)-v]*flux;
                image[v*Q+u]+=pulse*(1-frac);
                image[v*Q+u+1]+=pulse*frac;
            }
        }
    }
}
Image lights(float t){
    Image raw(Q*R),tmp(Q*R),core(Q*R),soft(Q*R),cloud(Q*R);
    curtain(raw,arc,t,1.07f,157,7);
    curtain(raw,farArc,t,.66f,84,32);
    curtain(raw,highArc,t,.32f,168,56);
    blur(raw,tmp,core,1);
    blur(core,tmp,soft,8);
    blur(soft,tmp,cloud,23);
    blur(cloud,tmp,raw,36);
    for(int i=0;i<R*Q;i++)core[i]=core[i]*.31f+soft[i]*.38f+cloud[i]*.29f+raw[i]*.56f;
    return core;
}
using Bytes=vector<uint8_t>;
Bytes frame(int num){
    float phase=tau*(num%frames)/frames;
    Image aura=lights(phase);
    Bytes output(W*H*3);
    for(int y=0;y<H;y++){
        int v=y/2;
        float magnify=.922f+.12f*y/shore;
        RGB a,b;
        for(int x=0;x<W;x++){
            int i=y*W+x;
            const Basin &p=land[i];
            RGB c=p.base;
            if(p.mirror){
                int j=p.mirror*3;
                c+=RGB{float(output[j]),float(output[j+1]),float(output[j+2])}*p.sky;
            }else if(p.sky>0){
                float u=(x-W*.61f)*.5f*magnify+Q*.61f;
                u=clamp(u,0.f,float(Q-2));
                int key=v*Q+int(u);
                a=lerp2(aura[key],aura[key+1],u-int(u));
                if(y&1){
                    b=lerp2(aura[key+Q],aura[key+Q+1],u-int(u));
                    a=(a+b)*.5f;
                }
                c+=RGB{a.r/(1+a.r/308),a.g/(1+a.g/342),a.b/(1+a.b/320)};
            }
            float grain=(randomAt(x,y)-.5f)*2.6f+.5f;
            output[i*3]=uint8_t(clamp(c.r+grain,0.f,255.f));
            output[i*3+1]=uint8_t(clamp(c.g+grain,0.f,255.f));
            output[i*3+2]=uint8_t(clamp(c.b+grain,0.f,255.f));
        }
    }
    return output;
}
int main(int argc,char **argv){
    sky();
    for(int i=0;i<5;i++)mountain(i);
    lake();
    int first=argc>1?atoi(argv[1]):0;
    int count=argc>2?atoi(argv[2]):frames;
    constexpr int workers=3;
    for(int f=first;f<first+count;f+=workers){
        array<future<Bytes>,workers> batch;
        int n=min(workers,first+count-f);
        for(int i=0;i<n;i++)batch[i]=async(launch::async,frame,i+f);
        for(int i=0;i<n;i++){
            Bytes data=batch[i].get();
            if(fwrite(data.data(),1,data.size(),stdout)!=data.size())return 1;
        }
    }
}
