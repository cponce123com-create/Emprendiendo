import { createServer } from 'node:http';

import { PrismaClient } from '@prisma/client';

const db = new PrismaClient();
const port = Number(process.env.PORT || 3000);
createServer(async (req, res) => {
  res.setHeader('Content-Type', 'application/json');
  if (req.method === 'GET' && req.url === '/health') {
    res.writeHead(200).end(JSON.stringify({ status: 'ok' }));
    return;
  }
  if (req.method === 'GET' && req.url === '/ready') {
    res.setHeader('Cache-Control', 'no-store');
    try {
      await db.$queryRaw`SELECT 1`;
      res.writeHead(200).end(JSON.stringify({ database: 'ready' }));
    } catch {
      res.writeHead(503).end(JSON.stringify({ database: 'unavailable' }));
    }
    return;
  }
  res.writeHead(404).end(JSON.stringify({ error: 'Not found' }));
}).listen(port, '0.0.0.0', () => console.log(`API listening on ${port}`));
