import http from "node:http";
import { readFile } from "node:fs/promises";
import { extname, resolve } from "node:path";
const root=resolve(process.cwd());
const types={".html":"text/html; charset=utf-8",".css":"text/css; charset=utf-8",".js":"text/javascript; charset=utf-8"};
http.createServer(async(req,res)=>{try{const pathname=new URL(req.url,"http://localhost").pathname;const file=pathname==="/"?"index.html":pathname.slice(1);if(file.includes(".."))throw new Error("invalid path");const body=await readFile(resolve(root,file));res.writeHead(200,{"content-type":types[extname(file)]||"application/octet-stream","cache-control":"no-store"});res.end(body);}catch{res.writeHead(404);res.end("Not found");}}).listen(4173,"127.0.0.1");
