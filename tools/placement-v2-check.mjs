import { readFileSync } from "node:fs";
import { nextPlacement, pickQuestions } from "./placement-v2-prototype.mjs";
const load = name => JSON.parse(readFileSync(new URL("../data/"+name,import.meta.url),"utf8")).entries;
const dictionary=load("hebrew-core-500.json"), tiers=load("hebrew-word-calibration-500.json"), bank=load("hebrew-recognition-bank-500.json");
if(dictionary.length!==500||tiers.length!==500||bank.length!==500||dictionary.some((w,i)=>w.id!==tiers[i].id||w.id!==bank[i].id||bank[i].tier!==tiers[i].proposed_core_tier))throw new Error("invalid candidate catalog");
const words=dictionary.map((w,i)=>({id:w.id,category:w.category,tier:tiers[i].proposed_core_tier}));
function runChecks(words) {
  let assertions=0, leaves=0;
  const check=(b,m)=>{assertions++;if(!b)throw new Error(m);};
  const walk=(choice,history=[])=>{
    const p=nextPlacement(choice,history);
    if(p.kind==="done"){
      leaves++;
      check(p.answered===5*history.length,"answer count");
      check(p.answered<=(choice==="unknown"?10:15),"budget");
      check(p.suggestedBand>=1&&p.suggestedBand<=6,"band bounds");
      check(p.selfAssessment===choice&&p.provisional===true,"no formal promotion");
      const probes=history.filter(r=>r.tiers.every(t=>t===r.tiers[0]));
      if(p.confirmedBand!==null){
        const actual=probes.filter(r=>r.tiers[0]===p.confirmedBand);
        check(actual.length>0&&actual.flatMap(r=>r.correct).filter(Boolean).length>=4*actual.length,"confirmed band requires real successful probe");
        check(p.confirmedBand===p.suggestedBand,"confirmed consistency");
      }
      check(p.ceilingReached===(p.confirmedBand===6),"ceiling");
      return;
    }
    check(history.length<(choice==="unknown"?2:3),"must terminate");
    const used=history.flatMap(r=>r.ids??[]);
    const ids=pickQuestions(p,words,used,[],123+history.length);
    check(new Set(ids).size===5&&ids.every(id=>!used.includes(id)),"no repeated words");
    check(ids.every((id,i)=>words.find(w=>w.id===id).tier===p.tiers[i]),"exact tier");
    check(JSON.stringify(ids)===JSON.stringify(pickQuestions(p,[...words].reverse(),used,[],123+history.length)),"determinism on reorder");
    const patterns=p.kind==="screen"?Array.from({length:32},(_,mask)=>Array.from({length:5},(_,i)=>!!(mask&(1<<i)))):Array.from({length:6},(_,n)=>Array.from({length:5},(_,i)=>i<n));
    for(const correct of patterns)walk(choice,[...history,{tiers:p.tiers,correct,ids}]);
  };
  for(const choice of ["none","alef","bet","gimel","dalet","unknown"])walk(choice);
  const answer=(p,n)=>({tiers:p.tiers,correct:Array.from({length:5},(_,i)=>i<n)});
  let h=[],p=nextPlacement("bet",h);
  h.push(answer(p,5));p=nextPlacement("bet",h);check(p.tiers[0]===5,"Bet 5/5 must probe tier 5");
  h.push(answer(p,2));p=nextPlacement("bet",h);check(p.kind==="done"&&p.confirmedBand===4,"failed harder tier cannot promote");
  h=[];p=nextPlacement("bet",h);h.push(answer(p,3));p=nextPlacement("bet",h);check(p.tiers[0]===4,"borderline repeat");
  h.push(answer(p,5));p=nextPlacement("bet",h);check(p.tiers[0]===5,"8/10 confirmed then probe up");
  let thrown=false;try{pickQuestions({kind:"probe",tiers:[6,6,6,6,6]},words.filter(w=>w.tier!==6))}catch(e){thrown=true}check(thrown,"no fallback to other tiers");
  thrown=false;try{nextPlacement("bet",[{tiers:[1,1,1,1,1],correct:[true,true,true,true,true]}])}catch(e){thrown=true}check(thrown,"reject wrong tier");
  const plan=nextPlacement("bet");const prev=pickQuestions(plan,words,[],[],77);
  check(pickQuestions(plan,words,[],prev,77).every(id=>!prev.includes(id)),"avoid previous quiz when possible");
  return {assertions,terminalPaths:leaves};
}
console.log(JSON.stringify(runChecks(words)));
