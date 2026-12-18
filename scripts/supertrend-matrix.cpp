// Standalone FundingPips M1 Supertrend research runner. See reports/supertrend-research-plan.md.
#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <ctime>
#include <fstream>
#include <iomanip>
#include <iostream>
#include <map>
#include <stdexcept>
#include <string>
#include <tuple>
#include <vector>
#include <zlib.h>

constexpr int DAY = 1440;
constexpr double RISK = 100;
constexpr std::array<int, 2> FRAMES{15, 30};
constexpr std::array<int, 3> LENGTHS{7, 10, 14};
constexpr std::array<double, 3> MULTS{2, 3, 4};
constexpr std::array<double, 2> STOPS{1.5, 2.25};
constexpr std::array<double, 3> TARGETS{1.25, 1.75, 2.5};

struct Minute { int t; double o,h,l,c; int spread; };
struct Bar { int end, first, after; double o,h,l,c; bool complete; };
struct Trend { double atr=0, upper=0, lower=0; int side=0; };
struct Signal { int entry, side; double atr; };
struct Preset { int family, frame, length, multiplier, stop, target, trail; };
struct Trade { int a,z,side; double entry,exit,risk,pnl; char reason;
    double size,stop,target,high,low;
};
struct Costs { double point,fallback,perUnit,percent,stress; bool historical=true; double slipPoints=1; };
struct Rules {
    int first=360, last=1200, cutoff=1260, hold=480, side=0, dailyCap=1;
    bool weekdays=true;
    double risk=RISK, maxSpreadRisk=.25;
};

static uint32_t u32(const unsigned char* a) {
    return (uint32_t(a[0])<<24)|(uint32_t(a[1])<<16)|(uint32_t(a[2])<<8)|a[3];
}
static int minuteTime(const unsigned char* a) {
    return int(((uint64_t(u32(a))<<32)|u32(a+4))/60000);
}

static std::vector<Minute> archive(const std::string& path) {
    gzFile file=gzopen(path.c_str(),"rb");
    if (!file) throw std::runtime_error("Cannot open "+path);
    gzbuffer(file,262144);
    unsigned char h[28];
    if(gzread(file,h,sizeof h)!=sizeof h || u32(h)!=0x46504d31 || u32(h+8)!=1000)
        throw std::runtime_error("Invalid archive header");
    const int count=int(u32(h+4));
    if(count<1 || count>3000000) throw std::runtime_error("Invalid archive count");
    std::vector<Minute> minutes;
    minutes.reserve(count);
    unsigned char chunk[4096*36];
    for(int first=0;first<count;first+=4096) {
        int n=std::min(4096,count-first);
        if(gzread(file,chunk,n*36)!=n*36) throw std::runtime_error("Truncated M1 data");
        for(int j=0;j<n;j++) {
            const auto* p=chunk+36*j;
            Minute x{minuteTime(p),u32(p+8)/1000.,u32(p+12)/1000.,u32(p+16)/1000.,u32(p+20)/1000.,int(u32(p+28))};
            if(x.l<=0 || x.h<std::max(x.o,x.c) || x.l>std::min(x.o,x.c) || (!minutes.empty() && x.t<=minutes.back().t))
                throw std::runtime_error("Invalid M1 row");
            minutes.push_back(x);
        }
    }
    if(minutes.front().t!=minuteTime(h+12)||minutes.back().t!=minuteTime(h+20)||gzread(file,chunk,1)!=0||gzclose(file)!=Z_OK)
        throw std::runtime_error("Archive range or checksum mismatch");
    return minutes;
}

static std::vector<Bar> aggregate(const std::vector<Minute>& m,int frame) {
    std::vector<Bar> bars;
    for(int i=0;i<(int)m.size();) {
        const int end=(m[i].t/frame+1)*frame;
        Bar b{end,i,i,m[i].o,m[i].h,m[i].l,m[i].c,false};
        while(i<(int)m.size() && m[i].t<end) {
            b.h=std::max(b.h,m[i].h); b.l=std::min(b.l,m[i].l); b.c=m[i].c;
            ++i;
        }
        b.after=i; b.complete=i-b.first==frame;
        bars.push_back(b);
    }
    return bars;
}

static std::vector<Trend> supertrend(const std::vector<Bar>& bars,int length,double factor) {
    std::vector<Trend> out(bars.size());
    double sum=0;
    for(size_t i=0;i<bars.size();++i) {
        const auto& b=bars[i];
        const double prev=i?bars[i-1].c:b.c;
        const double tr=std::max({b.h-b.l,std::abs(b.h-prev),std::abs(b.l-prev)});
        if(i<size_t(length-1)) {sum+=tr;continue;}
        auto& v=out[i];
        v.atr=i==size_t(length-1)?(sum+tr)/length:(out[i-1].atr*(length-1)+tr)/length;
        const double mid=(b.h+b.l)/2;
        v.upper=mid+factor*v.atr; v.lower=mid-factor*v.atr;
        if(i==size_t(length-1)) {v.side=-1;continue;}
        const auto& p=out[i-1];
        if(v.upper>=p.upper && prev<=p.upper) v.upper=p.upper;
        if(v.lower<=p.lower && prev>=p.lower) v.lower=p.lower;
        v.side=p.side<0?(b.c>v.upper?1:-1):(b.c<v.lower?-1:1);
    }
    return out;
}

struct Context {
    double ema20=0,ema50=0,rsi=50,adx=0,high20=0,low20=0,openingHigh=0,openingLow=0;
    int h4=0, slow=0;
};

static std::vector<Context> contexts(const std::vector<Bar>& b,const std::vector<Bar>& h4,const std::vector<Trend>& ht) {
    std::vector<Context> x(b.size());
    auto slow=supertrend(b,21,4.5);
    double gains=0,losses=0,atr=0,plus=0,minus=0,adx=0,openingHigh=0,openingLow=0;
    int h=-1, day=-1, openingMinutes=0;
    for(int i=0;i<(int)b.size();i++) {
        auto& c=x[i]; const auto& bar=b[i];
        while(h+1<(int)h4.size() && h4[h+1].end<=bar.end && h4[h+1].end<=b.back().end) ++h;
        c.h4=h>=0 && h4[h].complete && bar.end-h4[h].end<=240 ? ht[h].side:0;
        c.slow=slow[i].side;
        c.ema20=i?x[i-1].ema20+2.0/21*(bar.c-x[i-1].ema20):bar.c;
        c.ema50=i?x[i-1].ema50+2.0/51*(bar.c-x[i-1].ema50):bar.c;
        if(i) {
            const auto& p=b[i-1];
            double delta=bar.c-p.c,up=bar.h-p.h,down=p.l-bar.l;
            gains+=(std::max(delta,0.)-gains)/14; losses+=(std::max(-delta,0.)-losses)/14;
            c.rsi=gains+losses>0?100*gains/(gains+losses):50;
            atr+=(std::max({bar.h-bar.l,std::abs(bar.h-p.c),std::abs(bar.l-p.c)})-atr)/14;
            plus+=((up>down&&up>0?up:0)-plus)/14; minus+=((down>up&&down>0?down:0)-minus)/14;
            if(atr>0 && plus+minus>0) adx+=(100*std::abs(plus-minus)/(plus+minus)-adx)/14;
            c.adx=adx;
        }
        if(i>=20) {
            c.high20=b[i-20].h; c.low20=b[i-20].l;
            for(int j=i-19;j<i;j++) {c.high20=std::max(c.high20,b[j].h);c.low20=std::min(c.low20,b[j].l);}
        }
        int current=(bar.end-1)/DAY;
        if(current!=day) {day=current;openingHigh=0;openingLow=0;openingMinutes=0;}
        int clock=bar.end-day*DAY;
        if(clock>360 && clock<=480 && bar.complete) {
            openingMinutes+=bar.after-bar.first;
            openingHigh=std::max(openingHigh,bar.h);
            openingLow=openingLow>0?std::min(openingLow,bar.l):bar.l;
        } else if(clock>480 && openingMinutes==120) {c.openingHigh=openingHigh;c.openingLow=openingLow;}
    }
    return x;
}

static std::vector<Signal> signals(const std::vector<Minute>& m,const std::vector<Bar>& b,
    const std::vector<Trend>& t,const std::vector<Context>& x,int family,const Rules& rules={}) {
    std::vector<Signal> out;
    for(int i=200;i<(int)b.size();i++) {
        const auto& bar=b[i]; const auto& old=b[i-1]; const auto& c=x[i];
        const int clock=bar.end%DAY, weekday=(bar.end/DAY+3)%7;
        if((rules.weekdays && weekday>=5) || clock<rules.first || clock>=rules.last || !bar.complete || !old.complete ||
            bar.after>=(int)m.size() || m[bar.after].t!=bar.end || !t[i].side || t[i].atr<=0) continue;
        int side=t[i].side;
        bool flip=t[i-1].side==-side;
        bool pass=false;
        switch(family) {
            case 0: pass=flip;break;
            case 1: pass=flip&&(bar.c-c.ema50)*side>0&&(c.ema50-x[i-3].ema50)*side>0;break;
            case 2: pass=flip&&c.h4==side;break;
            case 3: pass=flip&&c.adx>=22;break;
            case 4: pass=flip&&(c.rsi-50)*side>=5;break;
            case 5: pass=c.slow==side&&(flip||x[i-1].slow!=side);break;
            case 6: pass=t[i-1].side==side&&(old.c-x[i-1].ema20)*side<=0&&(bar.c-c.ema20)*side>0;break;
            case 7: pass=t[i-1].side==side&&(side>0?bar.c>c.high20:bar.c<c.low20);break;
            case 8: pass=t[i-1].side==side&&bar.h-bar.l>=1.3*t[i-1].atr&&(side>0?bar.c>old.h:bar.c<old.l);break;
            case 9: pass=c.openingHigh>0&&c.openingLow>0&&(side>0?old.c<=c.openingHigh&&bar.c>c.openingHigh:old.c>=c.openingLow&&bar.c<c.openingLow);break;
        }
        if(pass) out.push_back({bar.after,side,t[i].atr});
    }
    return out;
}

struct Stats {
    int n=0,wins=0,losses=0,timeExits=0,maxLossStreak=0,lossStreak=0;
    double net=0,gain=0,loss=0,peak=0,dd=0,markPeak=0,markDd=0;
    std::array<double,60> months{};
    void mark(double low,double high) {
        markPeak=std::max(markPeak,net+high);
        markDd=std::max(markDd,markPeak-(net+low));
    }
    void add(double cash,char exit,int month) {
        ++n; if(exit=='X'||exit=='F') ++timeExits;
        if(cash>0) { gain+=cash; ++wins;lossStreak=0; }
        else if(cash<0) {loss-=cash;++losses;maxLossStreak=std::max(maxLossStreak,++lossStreak);}
        net+=cash; peak=std::max(peak,net); dd=std::max(dd,peak-net);
        if(month>=0 && month<60) months[month]+=cash;
    }
};

static double spread(const Minute& b,const Costs& c) {
    return (c.historical&&b.spread>0?b.spread*c.point:c.fallback)*c.stress;
}

struct Phase {int begin,end;};
static int monthIndex(int minute) {
    const time_t s=time_t(minute/1440)*86400; std::tm day{};
    gmtime_r(&s,&day);
    return (day.tm_year-122)*12+day.tm_mon;
}

static Stats simulate(const std::vector<Minute>& m,const std::vector<Bar>& b,const std::vector<Trend>& t,
    const std::vector<Signal>& entries,Preset p,Phase phase,Costs cost,std::vector<Trade>* ledger=nullptr,
    const Rules& rules={},double stopAtr=0,double rr=0) {
    Stats stats;
    int lastDay=-1,lastExit=-1,filledToday=0;
    const double multiple=stopAtr>0?stopAtr:STOPS[p.stop];
    const double reward=rr>0?rr:TARGETS[p.target];
    auto signal=std::lower_bound(entries.begin(),entries.end(),phase.begin,[&](const Signal& s,int time){return m[s.entry].t<time;});
    for(;signal!=entries.end();++signal) {
        int a=signal->entry; const auto& start=m[a]; int day=start.t/DAY; int side=signal->side;
        if(start.t>=phase.end) break;
        if(rules.side && side!=rules.side) continue;
        if(day!=lastDay) {lastDay=day;filledToday=0;}
        if(filledToday>=rules.dailyCap || a<=lastExit) continue;
        const double slippage=cost.point*cost.stress*cost.slipPoints;
        const double width=signal->atr*multiple;
        const double s0=spread(start,cost);
        if(width<=0 || s0>width*rules.maxSpreadRisk) continue;
        const double entry=start.o+(side>0?s0:0)+side*slippage;
        const double qty=rules.risk/width, target=entry+side*width*reward, initialStop=entry-side*width;
        double stop=initialStop, price=entry, high=entry, low=entry;
        char reason='X';
        int z=a;
        auto next=std::upper_bound(b.begin(),b.end(),start.t,[](int time,const Bar& bar){return time<bar.end;});
        const int deadline=std::min({start.t+rules.hold,day*DAY+rules.cutoff,phase.end-1});
        auto cash=[&](double v){return ((v-entry)*side-(cost.perUnit+cost.percent*(v+entry))*cost.stress)*qty;};
        for(;z<(int)m.size();++z) {
            const auto& bar=m[z];
            double q=side<0?spread(bar,cost):0;
            double o=bar.o+q,l=bar.l+q,h=bar.h+q;
            if(bar.t>=deadline) {
                // No later-phase print enters the ranking sample.
                if(bar.t>=phase.end) {--z;price=m[z].c+(side<0?spread(m[z],cost):0)-side*slippage;}
                else price=o-side*slippage;
                stats.mark(cash(price),cash(price));
                break;
            }
            bool flip=false;
            while(next!=b.end()&&next->end<=bar.t) {
                if(next->complete) {
                    const auto& tr=t[next-b.begin()];
                    if(tr.side==-side) flip=true;
                    if(p.trail&&tr.side==side) {
                        const double line=side>0?tr.lower:tr.upper+q;
                        stop=side>0?std::max(stop,line):std::min(stop,line);
                    }
                }
                ++next;
            }
            if(flip) {reason='F';price=o-side*slippage;stats.mark(cash(price),cash(price));break;}
            if(side>0?l<=stop:h>=stop) {
                reason='S';price=(side>0?std::min(stop,o):std::max(stop,o))-side*slippage;
                stats.mark(cash(price),cash(o));break;
            }
            if(z>a&&(side>0?h>=target:l<=target)) {
                reason='T';price=target;stats.mark(cash(side>0?l:h),cash(target));break;
            }
            if(ledger && z>a) {high=std::max(high,h);low=std::min(low,l);}
            if(z>a) stats.mark(cash(side>0?l:h),cash(side>0?h:l));
            else stats.mark(cash(side>0?l:h),cash(o));
        }
        if(z==(int)m.size()) break;
        ++filledToday;lastExit=z;
        const double pnl=cash(price);
        stats.add(pnl,reason,monthIndex(m[z].t));
        if(ledger) ledger->push_back({start.t,m[z].t,side,entry,price,width,pnl,reason,
            qty,initialStop,target,std::max(high,price),std::min(low,price)});
    }
    return stats;
}

#ifndef SUPERTREND_ANDROID
static void print(const Stats& s) {
    const int good=std::count_if(s.months.begin(),s.months.end(),[](double n){return n>0;});
    std::cout<<s.n<<' '<<s.wins<<' '<<s.losses<<' '<<s.net<<' '<<s.gain<<' '<<s.loss<<' '
             <<s.dd<<' '<<s.markDd<<' '<<s.timeExits<<' '<<s.maxLossStreak<<' '<<good;
}
static void params(Preset p) {
    std::cout<<p.family<<' '<<p.frame<<' '<<p.length<<' '<<p.multiplier<<' '<<p.stop<<' '<<p.target<<' '<<p.trail;
}

int main(int argc,char** argv) try {
    if(argc!=13) throw std::runtime_error("Usage: runner archive point fallback perUnit perSidePct trainStart valStart holdoutStart holdoutEnd mode requests dailyCap");
    const auto m=archive(argv[1]);
    Costs cost{std::stod(argv[2]),std::stod(argv[3]),std::stod(argv[4]),std::stod(argv[5]),1};
    const Phase train{std::stoi(argv[6]),std::stoi(argv[7])};
    const Phase val{train.end,std::stoi(argv[8])};
    const Phase holdout{val.end,std::stoi(argv[9])};
    const bool screen=std::string(argv[10])=="screen";
    const int dailyCap=std::stoi(argv[12]);
    if(dailyCap<1||dailyCap>20) throw std::runtime_error("Invalid daily trade cap");
    const auto h4=aggregate(m,240); const auto ht=supertrend(h4,10,3);
    std::cout<<std::setprecision(12);
    if(screen) {
        for(int frame:FRAMES) {
            auto b=aggregate(m,frame); auto x=contexts(b,h4,ht);
            for(int length:LENGTHS) for(int mult:MULTS) {
                auto t=supertrend(b,length,mult);
                for(int family=0;family<10;family++) {
                    auto e=signals(m,b,t,x,family);
                    for(int sl=0;sl<2;sl++) for(int tp=0;tp<3;tp++) for(int trail=0;trail<2;trail++) {
                        Preset p{family,frame,length,mult,sl,tp,trail};
                        Rules rules; rules.dailyCap=dailyCap;
                        params(p);std::cout<<' ';print(simulate(m,b,t,e,p,train,cost,nullptr,rules));
                        std::cout<<' ';print(simulate(m,b,t,e,p,val,cost,nullptr,rules));std::cout<<'\n';
                    }
                }
            }
            std::cerr<<frame<<"m completed\n";
        }
    } else {
        std::ifstream requests(argv[11]); Preset p;
        while(requests>>p.family>>p.frame>>p.length>>p.multiplier>>p.stop>>p.target>>p.trail) {
            int cap=dailyCap;
            if(requests.peek()==' '||requests.peek()=='\t') requests>>cap;
            Rules rules; rules.dailyCap=cap;
            auto b=aggregate(m,p.frame);auto t=supertrend(b,p.length,p.multiplier);auto x=contexts(b,h4,ht);
            auto e=signals(m,b,t,x,p.family);
            for(int fold=0;fold<4;fold++) {
                const auto phase=fold==0?train:fold==1?val:holdout;
                Costs stressed=cost;
                if(fold==3) stressed.stress=1.5;
                std::vector<Trade> trades;
                const auto s=simulate(m,b,t,e,p,phase,stressed,fold==3?nullptr:&trades,rules);
                std::cout<<"S ";params(p);std::cout<<' '<<cap<<' '<<fold<<' ';print(s);std::cout<<'\n';
                for(const auto& row:trades)
                    std::cout<<"T "<<row.a<<' '<<row.z<<' '<<row.side<<' '<<row.entry<<' '<<row.exit<<' '<<row.risk<<' '<<row.pnl<<' '<<row.reason<<'\n';
            }
        }
    }
    return 0;
} catch(const std::exception& e) {std::cerr<<e.what()<<'\n';return 1;}

#endif
