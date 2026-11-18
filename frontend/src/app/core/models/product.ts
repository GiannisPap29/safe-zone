export interface Product {
  id: string;
  name: string;
  description: string | null;
  price: number;
  quantity: number;
  userId: string;
  // /api/media/images/{id} URLs in upload order (the first is the cover), linked by the backend (Kafka)
  imageUrls: string[];
}

// Body of POST /api/products and PUT /api/products/{id}. The owner comes from the token, not from here.
export interface ProductRequest {
  name: string;
  description: string;
  price: number;
  quantity: number;
}
