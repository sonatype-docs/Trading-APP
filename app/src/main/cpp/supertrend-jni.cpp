#include <android/asset_manager_jni.h>
#include <jni.h>
#include <memory>
#define SUPERTREND_ANDROID
#include "../../../../scripts/supertrend-matrix.cpp"

namespace {
using Asset = std::unique_ptr<AAsset, decltype(&AAsset_close)>;

void readFully(AAsset* asset,unsigned char* bytes,int count) {
    while(count>0) {
        int n=AAsset_read(asset,bytes,count);
        if(n<=0) throw std::runtime_error("Truncated FundingPips archive");
        bytes+=n;count-=n;
    }
}

std::vector<Minute> readAsset(AAssetManager* manager,const std::string& path) {
    Asset asset(AAssetManager_open(manager,path.c_str(),AASSET_MODE_STREAMING),AAsset_close);
    if(!asset) throw std::runtime_error("Missing "+path);
    unsigned char header[28];
    readFully(asset.get(),header,sizeof header);
    int rows=int(u32(header+4));
    if(u32(header)!=0x46504d31 || u32(header+8)!=1000 || rows<=0 || rows>3000000)
        throw std::runtime_error("Invalid FundingPips archive header");
    std::vector<Minute> out;
    out.reserve(rows);
    unsigned char block[4096*36];
    for(int start=0;start<rows;start+=4096) {
        int n=std::min(4096,rows-start);
        readFully(asset.get(),block,n*36);
        for(int i=0;i<n;i++) {
            const auto* p=block+36*i;
            Minute m{minuteTime(p),u32(p+8)/1000.,u32(p+12)/1000.,u32(p+16)/1000.,u32(p+20)/1000.,int(u32(p+28))};
            if(m.l<=0 || m.l>std::min(m.o,m.c) || m.h<std::max(m.o,m.c) || (!out.empty()&&m.t<=out.back().t))
                throw std::runtime_error("Invalid FundingPips archive candle");
            out.push_back(m);
        }
    }
    if(out.front().t!=minuteTime(header+12)||out.back().t!=minuteTime(header+20)||AAsset_read(asset.get(),block,1)!=0)
        throw std::runtime_error("FundingPips archive length mismatch");
    return out;
}

struct Session {
    std::vector<Minute> candles;
    std::vector<Bar> h4,bars;
    std::vector<Trend> h4Trend,trend;
    std::vector<Context> context;
    std::vector<Signal> entries;
    Rules rules;
    Costs costs{};
    std::array<Phase,3> phases{};
    double stress=1.5;
    int frame=0,length=0,factor=0,family=-1;

    void prepare(int f,int l,int multiplier,int strategy) {
        if(frame!=f) {
            bars=aggregate(candles,f);
            context=contexts(bars,h4,h4Trend);
        }
        if(frame!=f||length!=l||factor!=multiplier) {
            trend=supertrend(bars,l,multiplier/1000.);
            family=-1;
        }
        if(family!=strategy) entries=signals(candles,bars,trend,context,strategy,rules);
        frame=f;length=l;factor=multiplier;family=strategy;
    }
};

std::vector<double> values(JNIEnv* env,jdoubleArray array) {
    std::vector<double> result(env->GetArrayLength(array));
    env->GetDoubleArrayRegion(array,0,result.size(),result.data());
    return result;
}
jdoubleArray doubles(JNIEnv* env,const std::vector<double>& out) {
    auto result=env->NewDoubleArray(out.size());
    if(result) env->SetDoubleArrayRegion(result,0,out.size(),out.data());
    return result;
}
void error(JNIEnv* env,const std::exception& e) {
    env->ThrowNew(env->FindClass("java/lang/IllegalStateException"),e.what());
}
void addStats(std::vector<double>& out,const Stats& s) {
    out.insert(out.end(),{double(s.n),double(s.wins),double(s.losses),s.net,s.gain,s.loss,s.dd,s.markDd,
        double(s.timeExits),double(s.maxLossStreak),
        double(std::count_if(s.months.begin(),s.months.end(),[](double x){return x>0;}))});
}
}

extern "C" JNIEXPORT jlong JNICALL
Java_com_btcusdt_lab_engine_SupertrendNative_open(JNIEnv* env,jobject,jobject assets,jstring assetPath,jdoubleArray settings) try {
    auto config=values(env,settings);
    if(config.size()!=19) throw std::runtime_error("Invalid Supertrend execution settings");
    auto manager=AAssetManager_fromJava(env,assets);
    if(!manager) throw std::runtime_error("Android assets unavailable");
    const char* raw=env->GetStringUTFChars(assetPath,nullptr);
    if(!raw) return 0;
    std::string path(raw);
    env->ReleaseStringUTFChars(assetPath,raw);
    auto s=std::make_unique<Session>();
    s->candles=readAsset(manager,path);
    s->h4=aggregate(s->candles,240);
    s->h4Trend=supertrend(s->h4,10,3);
    s->phases={Phase{int(config[0]),int(config[1])},Phase{int(config[1]),int(config[2])},Phase{int(config[2]),int(config[3])}};
    s->costs={config[4],config[5],config[6],config[7],1,config[8]!=0,config[9]};
    s->stress=config[10];
    s->rules={int(config[11]),int(config[12]),int(config[13]),int(config[14]),int(config[15]),int(config[16]),
        config[17]!=0,config[18],.25};
    return reinterpret_cast<jlong>(s.release());
} catch(const std::exception& e) { error(env,e);return 0; }

extern "C" JNIEXPORT void JNICALL
Java_com_btcusdt_lab_engine_SupertrendNative_close(JNIEnv*,jobject,jlong handle) {
    delete reinterpret_cast<Session*>(handle);
}

extern "C" JNIEXPORT jdoubleArray JNICALL
Java_com_btcusdt_lab_engine_SupertrendNative_evaluate(JNIEnv* env,jobject,jlong handle,jint frame,jint length,
    jint factor,jint family,jdoubleArray parameters,jboolean details) try {
    auto& s=*reinterpret_cast<Session*>(handle);
    auto variants=values(env,parameters);
    if(variants.empty()||variants.size()%4||frame<1||length<2||factor<=0||family<0||family>9)
        throw std::runtime_error("Invalid Supertrend preset");
    s.prepare(frame,length,factor,family);
    std::vector<double> result;
    for(size_t i=0;i<variants.size();i+=4) {
        const auto [stop,rr,trail]=std::tuple{variants[i],variants[i+1],variants[i+2]};
        auto rules=s.rules;
        rules.side=int(variants[i+3]);
        Preset p{family,frame,length,0,0,0,int(trail)};
        std::vector<Trade> ledger;
        for(int fold=0;fold<(details?3:4);fold++) {
            Costs costs=s.costs;
            if(fold==3) costs.stress=s.stress;
            std::vector<Trade> trades;
            const auto stats=simulate(s.candles,s.bars,s.trend,s.entries,p,s.phases[std::min(fold,2)],costs,
                details?&trades:nullptr,rules,stop,rr);
            if(details) ledger.insert(ledger.end(),trades.begin(),trades.end());
            else addStats(result,stats);
        }
        for(const auto& t:ledger) result.insert(result.end(),
            {double(t.a),double(t.z),double(t.side),t.entry,t.exit,t.pnl,double(t.reason),t.size,t.stop,t.target,t.high,t.low});
    }
    return doubles(env,result);
} catch(const std::exception& e) { error(env,e);return nullptr; }
