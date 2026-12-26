const stamp=(value,fallback=0)=>{if(value==null||value==="")return fallback;const n=Number(value);if(Number.isFinite(n)&&n>0)return n;const d=Date.parse(value);return Number.isFinite(d)?d:fallback;};
export function mergeCalculationRecords(localRecords=[],remoteRows=[]){
 const active=new Map(),tombstones=new Map();
 for(const row of remoteRows){const id=row?.record_id;if(!id)continue;if(row.deleted_at){tombstones.set(id,stamp(row.deleted_at,stamp(row.updated_at)));continue;}if(row.payload?.id)active.set(id,{record:row.payload,date:stamp(row.payload.date,stamp(row.updated_at))});}
 for(const record of localRecords){if(!record?.id)continue;const localDate=stamp(record.date),deleted=tombstones.get(record.id);if(deleted!=null&&localDate<=deleted){active.delete(record.id);continue;}const remote=active.get(record.id);if(!remote||localDate>=remote.date){active.set(record.id,{record,date:localDate});if(deleted!=null)tombstones.delete(record.id);}}
 return [...active.values()].map(item=>item.record).sort((a,b)=>stamp(b.date)-stamp(a.date));
}
