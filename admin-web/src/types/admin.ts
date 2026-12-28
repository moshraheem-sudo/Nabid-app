import type { Timestamp } from "firebase/firestore";

export type AdminRole = "SUPER_ADMIN" | "ADMIN" | "MODERATOR" | "SUPPORT";

export type NavSection =
  | "dashboard"
  | "users"
  | "reports"
  | "support"
  | "content"
  | "admins";

export interface AuthenticatedAdmin {
  uid: string;
  email: string;
  displayName: string;
  photoURL: string;
  role: AdminRole;
}

export interface UserPrivateRecord {
  id: string;
  userId: string;
  email?: string;
  displayName: string;
  username: string;
  bio?: string;
  photoUrl?: string;
  autoScrollEnabled?: boolean;
  notificationsEnabled?: boolean;
  accountStatus?: "ACTIVE" | "DISABLED" | "BANNED";
  disabledReason?: string;
  moderatedBy?: string;
  moderatedAt?: Timestamp;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface PublicProfileRecord {
  id: string;
  userId: string;
  username: string;
  displayName: string;
  bio?: string;
  photoUrl?: string;
  official?: boolean;
  accountStatus?: "ACTIVE" | "DISABLED" | "BANNED";
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface VideoRecord {
  id: string;
  ownerId: string;
  title: string;
  description?: string;
  hashtags?: string[];
  mentions?: string[];
  authorName: string;
  authorUsername: string;
  mediaType?: "VIDEO" | "PHOTO";
  sourceType: "FILE" | "REMOTE";
  sourceUrl?: string;
  storagePath?: string;
  localFileName?: string;
  audioTitle?: string;
  mimeType: string;
  likeCount: number;
  seriesId?: string;
  seriesTitle?: string;
  partIndex?: number;
  totalParts?: number;
  durationMs?: number;
  moderationStatus?: "ACTIVE" | "HIDDEN" | "REMOVED";
  moderationNote?: string;
  moderatedBy?: string;
  moderatedAt?: Timestamp;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export type ReportStatus = "OPEN" | "IN_REVIEW" | "RESOLVED" | "DISMISSED";

export interface ReportRecord {
  id: string;
  reporterId: string;
  targetType: "VIDEO" | "USER";
  targetId: string;
  targetUserId?: string;
  reason: string;
  note?: string;
  status?: ReportStatus;
  reviewedBy?: string;
  reviewedByEmail?: string;
  reviewedAt?: Timestamp;
  resolutionNote?: string;
  actionTaken?: string;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export type TicketStatus = "OPEN" | "IN_PROGRESS" | "RESOLVED" | "CLOSED";
export type TicketPriority = "LOW" | "NORMAL" | "HIGH" | "URGENT";

export interface SupportTicketRecord {
  id: string;
  userId: string;
  displayName?: string;
  userEmail?: string;
  category: string;
  message: string;
  status: TicketStatus;
  priority?: TicketPriority;
  assignedTo?: string;
  assignedToEmail?: string;
  lastReplyAt?: Timestamp;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface SupportReplyRecord {
  id: string;
  senderId: string;
  senderName?: string;
  senderEmail?: string;
  senderRole: AdminRole;
  body: string;
  internalNote?: boolean;
  createdAt?: Timestamp;
}

export interface AdminUserRecord {
  id: string;
  uid: string;
  email?: string;
  displayName?: string;
  role: AdminRole;
  grantedBy?: string;
  updatedAt?: Timestamp;
}

export interface AuditLogRecord {
  id: string;
  actorUid: string;
  actorEmail?: string;
  actorRole: AdminRole;
  action: string;
  targetType: string;
  targetId: string;
  details?: string;
  result: "SUCCESS" | "FAILURE";
  createdAt?: Timestamp;
}
