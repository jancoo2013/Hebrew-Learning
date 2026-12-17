// Reference model only; not Android runtime. No external dependencies.
export function nextPlacement(choice, completed = []) {
  const starts = {alef:1,bet:4,gimel:5,dalet:6};
  const fail = msg => { throw new Error(msg); };
  if (!["none","unknown",...Object.keys(starts)].includes(choice)) fail("invalid choice");
  const block = (tier) => ({kind:"probe",tiers:Array(5).fill(tier)});
  const finish = (band, confirmed, answered) => ({
    kind:"done", suggestedBand:band, confirmedBand:confirmed, answered,
    ceilingReached:confirmed===6, provisional:true, selfAssessment:choice
  });
  let decision = choice==="none" ? finish(1,null,0) :
    choice==="unknown" ? {kind:"screen",tiers:[1,2,3,4,5]} : block(starts[choice]);
  const observations = [];
  for (const round of completed) {
    if (decision.kind==="done") fail("answers after completion");
    if (!Array.isArray(round.tiers)||round.tiers.length!==5||
        round.tiers.some((t,i)=>t!==decision.tiers[i])||
        !Array.isArray(round.correct)||round.correct.length!==5||
        round.correct.some(v=>typeof v!=="boolean")) fail("answers do not match planned round");
    const correct = round.correct.filter(Boolean).length;
    const kind = decision.kind;
    const tier = decision.tiers[0];
    observations.push({kind,tier,correct});
    const answered=observations.length*5;
    if (kind==="screen") {
      const firstMiss=round.correct.indexOf(false);
      decision=block(firstMiss===-1?6:firstMiss+1);
      continue;
    }
    if(choice==="unknown") {
      decision=correct>=4?finish(tier,tier,answered):finish(Math.max(1,tier-1),null,answered);
      continue;
    }
    const same=observations.filter(o=>o.kind==="probe"&&o.tier===tier);
    const total=same.reduce((s,o)=>s+o.correct,0);
    const passed=total>=4*same.length;
    const confirmed=[...new Set(observations.map(o=>o.tier))].filter(t=>{
      const samples=observations.filter(o=>o.tier===t);
      return samples.reduce((s,o)=>s+o.correct,0)>=4*samples.length;
    }).sort((a,b)=>b-a)[0]??null;
    const tried=t=>observations.some(o=>o.tier===t);
    if (passed) {
      decision=answered<15&&tier<6&&!tried(tier+1)?block(tier+1):finish(confirmed,confirmed,answered);
    } else if (correct===3&&same.length===1&&answered<15) {
      decision=block(tier);
    } else if (confirmed!==null) {
      decision=finish(confirmed,confirmed,answered);
    } else if (answered<15&&tier>1&&!tried(tier-1)) {
      decision=block(tier-1);
    } else {
      decision=finish(Math.max(1,tier-1),null,answered);
    }
  }
  return decision;
}

export function pickQuestions(plan, words, usedIds=[], previousIds=[], seed=0) {
  if (plan.kind==="done") return [];
  if (!["screen","probe"].includes(plan.kind)||!Array.isArray(plan.tiers)||
      plan.tiers.length!==5||plan.tiers.some(t=>!Number.isInteger(t)||t<1||t>6)) throw new Error("invalid plan");
  if(!Number.isSafeInteger(seed)||new Set(words.map(w=>w.id)).size!==words.length||
     words.some(w=>typeof w.id!=="string"||!w.id||!w.category||!Number.isInteger(w.tier)||w.tier<1||w.tier>6))
     throw new Error("invalid question pool");
  const used=new Set(usedIds), previous=new Set(previousIds), categoryCounts=new Map();
  let state=seed>>>0;
  const random=()=>{state=(Math.imul(state,1664525)+1013904223)>>>0;return state/4294967296;};
  const chosen=[];
  for(const tier of plan.tiers){
    let pool=words.filter(w=>w.tier===tier&&!used.has(w.id)).sort((a,b)=>a.id<b.id?-1:a.id>b.id?1:0);
    if(!pool.length)throw new Error("insufficient unused questions in exact tier "+tier);
    const fresh=pool.filter(w=>!previous.has(w.id));
    if(fresh.length)pool=fresh;
    const minimum=Math.min(...pool.map(w=>categoryCounts.get(w.category)??0));
    pool=pool.filter(w=>(categoryCounts.get(w.category)??0)===minimum);
    const word=pool[Math.floor(random()*pool.length)];
    chosen.push(word.id);used.add(word.id);
    categoryCounts.set(word.category,(categoryCounts.get(word.category)??0)+1);
  }
  return chosen;
}
