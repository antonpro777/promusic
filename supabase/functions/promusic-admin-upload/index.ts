import { createClient } from "npm:@supabase/supabase-js@2";
const HASH = "547cf3efbb19a018f3d872390264904b7f7ced8da51ed48ca76a57c7babd7cd3";
const cors = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"apikey,authorization,content-type,x-admin-token","Access-Control-Allow-Methods":"POST,OPTIONS","Content-Type":"application/json"};
const reply=(data:unknown,status=200)=>new Response(JSON.stringify(data),{status,headers:cors});
async function hash(s:string){const d=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(s));return Array.from(new Uint8Array(d),b=>b.toString(16).padStart(2,"0")).join("");}
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS") return new Response("ok",{headers:cors});
 if(req.method!=="POST") return reply({error:"Method not allowed"},405);
 if(await hash(req.headers.get("x-admin-token")||"")!==HASH) return reply({error:"Нет доступа администратора"},401);
 try{
  const body=await req.json();
  const client=createClient(Deno.env.get("SUPABASE_URL")!,Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,{auth:{persistSession:false}});
  if(body.action==="sign"){
   const folder=body.kind==="cover"?"covers":"tracks";
   const name=String(body.fileName||"audio").replace(/[^a-zA-Z0-9._-]+/g,"_").slice(-120);
   const path=folder+"/"+crypto.randomUUID()+"-"+name;
   const {data,error}=await client.storage.from("promusic-library").createSignedUploadUrl(path);
   if(error||!data)return reply({error:error?.message||"Upload signing failed"},400);
   return reply({path:data.path,token:data.token});
  }
  if(body.action==="register"){
   const path=String(body.filePath||""); const cover=body.coverPath?String(body.coverPath):null;
   if(!path.startsWith("tracks/")||(cover&&!cover.startsWith("covers/")))return reply({error:"Invalid path"},400);
   const fileName=String(body.fileName||"audio").slice(0,255);
   const {data,error}=await client.from("library_tracks").insert({title:String(body.title||fileName).slice(0,255),artist:String(body.artist||"Неизвестный исполнитель").slice(0,255),file_name:fileName,file_path:path,cover_path:cover,is_active:true}).select("id").single();
   if(error)return reply({error:error.message},400);
   return reply({ok:true,id:data.id});
  }
  return reply({error:"Unknown action"},400);
 }catch(e){return reply({error:e instanceof Error?e.message:"Unknown error"},500);}
});