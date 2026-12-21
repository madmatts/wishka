/** Response types of the Wishka API (mirror the backend DTO records). */

export interface PingResponse {
  message: string
  locale: string
}

export type AuthProvider = 'GOOGLE'

export interface LinkedLogin {
  provider: AuthProvider
  email: string | null
}

/** GET /api/me: the logged-in user's own profile (owner-facing, never reservation data). */
export interface Me {
  id: number
  email: string
  displayName: string
  locale: 'pl' | 'en'
  emailVerified: boolean
  hasPassword: boolean
  linkedLogins: LinkedLogin[]
  /** Account created during the early-access period (D-44). Not shown in the UI yet. */
  earlyAccess: boolean
}

export interface AuthConfig {
  googleEnabled: boolean
}

export interface PasswordResetCheck {
  email: string
}

export interface RegisterRequest {
  email: string
  password: string
  displayName: string
  acceptPrivacyPolicy: boolean
  locale: 'pl' | 'en'
  /** An invitation (`/invite/<token>`) or public list (`/l/<token>`) the verification link brings the user back to. */
  returnPath?: string
}

export interface UpdateMeRequest {
  displayName?: string
  locale?: 'pl' | 'en'
}

// --- Items (Phase 2) ---------------------------------------------------------------------------------------------

export type ItemPriority = 'MUST_HAVE' | 'NICE_TO_HAVE'
export type ItemStatus = 'ACTIVE' | 'BOUGHT_BY_OWNER' | 'RECEIVED_AS_GIFT' | 'DELETED'
export type ItemView = 'ACTIVE' | 'ARCHIVE'

/** Owner view of an item (`/api/me/items`). Never carries reservation data (golden rule 1). */
export interface OwnerItem {
  id: number
  name: string
  url: string | null
  imageUrl: string | null
  description: string | null
  /** Decimal amount as a JSON number, e.g. 1299.0 */
  price: number | null
  currency: string
  priority: ItemPriority
  note: string | null
  status: ItemStatus
  statusChangedAt: string
  createdAt: string
  updatedAt: string
}

export interface ItemList {
  items: OwnerItem[]
  activeCount: number
  archiveCount: number
}

export interface ItemRequest {
  name: string
  url: string | null
  imageId: string | null
  description: string | null
  price: number | null
  currency: string
  priority: ItemPriority
  note: string | null
}

export type Occasion = 'BIRTHDAY' | 'NAME_DAY' | 'CHRISTMAS' | 'WEDDING' | 'BABY' | 'OTHER'

/** The list's public link; the owner can copy it again at any time (D-12). */
export interface ShareLink {
  token: string
  url: string
  createdAt: string
}

export interface SharedCircle {
  id: number
  name: string
}

/** One of my circles and whether it sees the list (`/api/me/wishlists/{id}/shares`). */
export interface CircleShare extends SharedCircle {
  memberCount: number
  shared: boolean
}

export interface ListShares {
  circles: CircleShare[]
}

/** A list on the owner's overview (`/api/me/wishlists`). Never carries reservation data (golden rule 1). */
export interface WishlistSummary {
  id: number
  name: string
  occasion: Occasion | null
  occasionLabel: string | null
  /** ISO date (`2027-03-14`) */
  occasionDate: string | null
  /** Active items only; archived ones are hidden (D-8). */
  itemCount: number
  shareLink: ShareLink | null
  /** The owner's circles that see the list (Phase 5). */
  sharedWith: SharedCircle[]
  createdAt: string
  updatedAt: string
}

/** One list as its owner sees it: its active items in the owner's order. */
export interface WishlistDetail {
  id: number
  name: string
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
  items: OwnerItem[]
  shareLink: ShareLink | null
  /** The owner's circles that see the list (Phase 5). */
  sharedWith: SharedCircle[]
  createdAt: string
  updatedAt: string
}

export interface WishlistList {
  wishlists: WishlistSummary[]
}

export interface WishlistRequest {
  name: string
  occasion: Occasion | null
  occasionLabel: string | null
  occasionDate: string | null
}

export type PreviewOutcome = 'FOUND' | 'PARTIAL' | 'NOT_FOUND' | 'BLOCKED' | 'UNAVAILABLE'
export type PreviewField = 'NAME' | 'PRICE' | 'IMAGE' | 'DESCRIPTION'

/** POST /api/me/items/preview: what we could read from the shop page. */
export interface ItemPreview {
  outcome: PreviewOutcome
  url: string
  name: string | null
  description: string | null
  price: number | null
  currency: string | null
  imageId: string | null
  imageUrl: string | null
  missing: PreviewField[]
}

export interface UploadedImage {
  id: string
  url: string
}

// --- Early access (Phase 3b) ---------------------------------------------------------------------------------------

/** GET /api/public/early-access/config: what the public pre-launch pages need before rendering. */
export interface EarlyAccessConfig {
  /** The early-access page is on (D-39); off after the launch. */
  enabled: boolean
  /** Cloudflare Turnstile site key; `null` when Turnstile isn't configured (no widget shown). */
  turnstileSiteKey: string | null
  contactEmail: string
}

export interface EarlyAccessSignUpRequest {
  email: string
  consent: boolean
  locale: 'pl' | 'en'
  turnstileToken: string
}

// --- Circles and invitations (Phase 4) -----------------------------------------------------------------------------

/** One of my circles in the overview. Owner view (`/api/me/circles`). */
export interface OwnerCircleSummary {
  id: number
  name: string
  memberCount: number
  pendingInvitationCount: number
  /** Display names of the first few members, for the avatar stack. */
  memberPreview: string[]
  createdAt: string
}

export interface OwnerCircleList {
  circles: OwnerCircleSummary[]
  /** Circles one person may have (5). */
  max: number
}

export interface OwnerMember {
  userId: number
  displayName: string
  email: string
  /** Where the invitation went, when the person joined with another address (D-3). */
  invitedEmail: string | null
  joinedAt: string
}

export type OwnerInvitationStatus = 'PENDING' | 'EXPIRED'

export interface OwnerInvitation {
  id: number
  email: string
  status: OwnerInvitationStatus
  expiresAt: string
  sentAt: string
  /** Who accepted it and still has to confirm their email (D-45); null when not claimed. */
  claimedByName: string | null
}

export interface OwnerCircleDetail {
  id: number
  name: string
  members: OwnerMember[]
  invitations: OwnerInvitation[]
  createdAt: string
  updatedAt: string
}

/** Fellow members are shown by display name only. */
export interface CirclePerson {
  displayName: string
}

/** A circle I'm a member of (`/api/shared/circles`). `otherMembers` excludes me and the owner. */
export interface MemberCircleSummary {
  id: number
  name: string
  owner: CirclePerson
  otherMembers: CirclePerson[]
  joinedAt: string
}

export interface MemberCircleList {
  circles: MemberCircleSummary[]
}

export type InvitationStatus = 'PENDING' | 'ACCEPTED' | 'DECLINED' | 'EXPIRED'

/** The invitation landing page (`/api/public/invitations/{token}`). */
export interface InvitationView {
  circleName: string
  inviterName: string
  /** The address it went to; only for a logged-in viewer (D-45). */
  invitedEmail: string | null
  /** The address masked (`an***@gmail.com`), always present. */
  invitedEmailHint: string
  status: InvitationStatus
  expiresAt: string
  /** Present when someone is logged in. `claimedByYou`: accepted while unconfirmed, joins after confirming (D-45). */
  viewer: { ownCircle: boolean; alreadyMember: boolean; claimedByYou: boolean } | null
}

export interface AcceptedInvitation {
  circleId: number
  circleName: string
  ownerName: string
  /** The email isn't confirmed yet: the invitation is held and membership starts after confirming (D-45). */
  pendingVerification: boolean
}
