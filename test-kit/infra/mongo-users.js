// MongoDB's first lock (Phase S, session 9). Run it ONCE, while the server is still open:
//
//     docker exec -i -e CATTREE_MONGO_PASSWORD -e CATTREE_AUDIT_PASSWORD -e CATTREE_MONGO_OWNER_PASSWORD \
//         cattree-mongo mongosh --quiet --file /dev/stdin < mongo-users.js
//
// Then add   command: ["--auth"]   below the image of mongo in compose.yaml, and run docker compose up -d mongo.
const secret = name => { if (!process.env[name]) throw new Error('First: export ' + name + '=...'); return process.env[name]; };
const app = db.getSiblingDB('cattree'), log = db.getSiblingDB('cattree_audit'), admin = db.getSiblingDB('admin');

// The app's normal user: everything in the database cattree, and nothing anywhere else.
app.createUser({ user: 'cattree', pwd: secret('CATTREE_MONGO_PASSWORD'), roles: ['readWrite'] });

// The audit log lives in a database of its own. Its user may add entries and read them. It can't change or delete one.
log.audit_log.createIndex({ who: 1, _id: -1 });
log.audit_log.createIndex({ action: 1, _id: -1 });
log.createRole({ role: 'appendOnly', roles: [], privileges: [
  { resource: { db: 'cattree_audit', collection: 'audit_log' }, actions: ['insert', 'find'] } ] });
log.createUser({ user: 'audit', pwd: secret('CATTREE_AUDIT_PASSWORD'), roles: ['appendOnly'] });

// You, for repairs. The app never gets this password.
admin.createUser({ user: 'owner', pwd: secret('CATTREE_MONGO_OWNER_PASSWORD'), roles: ['root'] });
print('Three users are ready. Now switch the lock on.');
