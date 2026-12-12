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
