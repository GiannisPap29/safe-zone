// An image stored by media-service. productId is null for a seller's avatar.
export interface Media {
  id: string;
  url: string;
  productId: string | null;
}
