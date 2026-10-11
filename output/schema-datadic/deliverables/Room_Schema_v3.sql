-- SOSAppPro Room schema 3: application tables and explicit indexes only.
-- No foreign keys or SQL DEFAULT clauses are added.

CREATE TABLE IF NOT EXISTS `users` (`slot` INTEGER NOT NULL, `localUuid` TEXT NOT NULL, `nodeId` TEXT NOT NULL, `displayName` TEXT NOT NULL, `cloudUid` TEXT, `revision` INTEGER NOT NULL, `syncedRevision` INTEGER NOT NULL, `rescuer` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`slot`));

CREATE TABLE IF NOT EXISTS `messages` (`id` TEXT NOT NULL, `originNodeId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `payload` TEXT NOT NULL, `mine` INTEGER NOT NULL, `active` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `expiresAt` INTEGER NOT NULL, `hops` INTEGER NOT NULL, `peerAckRevision` INTEGER NOT NULL, `cloudAckRevision` INTEGER NOT NULL, PRIMARY KEY(`id`));

CREATE INDEX IF NOT EXISTS `index_messages_originNodeId` ON `messages` (`originNodeId`);

CREATE INDEX IF NOT EXISTS `index_messages_updatedAt` ON `messages` (`updatedAt`);

CREATE TABLE IF NOT EXISTS `outbox` (`key` TEXT NOT NULL, `type` TEXT NOT NULL, `entityId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `state` TEXT NOT NULL, `attempts` INTEGER NOT NULL, `errorCode` TEXT, PRIMARY KEY(`key`));

CREATE TABLE IF NOT EXISTS `peer_receipts` (`messageId` TEXT NOT NULL, `revision` INTEGER NOT NULL, `peerId` TEXT NOT NULL, `receivedAt` INTEGER NOT NULL, PRIMARY KEY(`messageId`, `revision`, `peerId`));

CREATE TABLE IF NOT EXISTS `chat_rooms` (`accountUid` TEXT NOT NULL, `id` TEXT NOT NULL, `title` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, `memberCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`accountUid`, `id`));

CREATE TABLE IF NOT EXISTS `chat_messages` (`accountUid` TEXT NOT NULL, `id` TEXT NOT NULL, `roomId` TEXT NOT NULL, `senderUid` TEXT NOT NULL, `senderName` TEXT NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `serverAt` INTEGER NOT NULL, `fileName` TEXT NOT NULL, `mime` TEXT NOT NULL, `bytes` INTEGER NOT NULL, `localPath` TEXT NOT NULL, `storagePath` TEXT NOT NULL, `state` TEXT NOT NULL, `error` TEXT NOT NULL, `seen` INTEGER NOT NULL, PRIMARY KEY(`accountUid`, `id`));

CREATE INDEX IF NOT EXISTS `index_chat_messages_accountUid_roomId_createdAt` ON `chat_messages` (`accountUid`, `roomId`, `createdAt`);

CREATE TABLE IF NOT EXISTS `direct_rooms` (`nodeId` TEXT NOT NULL, `name` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`nodeId`));

CREATE TABLE IF NOT EXISTS `direct_messages` (`id` TEXT NOT NULL, `peerNodeId` TEXT NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `receivedAt` INTEGER NOT NULL, `mine` INTEGER NOT NULL, `payload` TEXT NOT NULL, `delivered` INTEGER NOT NULL, `seen` INTEGER NOT NULL, PRIMARY KEY(`id`));

CREATE INDEX IF NOT EXISTS `index_direct_messages_peerNodeId_receivedAt` ON `direct_messages` (`peerNodeId`, `receivedAt`);
