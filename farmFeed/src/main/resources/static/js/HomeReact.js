const API_BASE_URL = globalThis.API_BASE_URL || window.API_BASE_URL || window.location.origin;
const FERTILIZER_API = `${API_BASE_URL}/api/products/catalog`;
const FERTILIZER_FALLBACK_API = `${API_BASE_URL}/api/fertilizers`;
const CACHE_KEY = "farmfeed_products_cache_v4";
const CACHE_TTL_MS = 5 * 60 * 1000;

const e = React.createElement;

// Map raw primary_category to display name
function mapPrimaryCategory(raw) {
  if (!raw) return "Other";
  const normalized = raw.toLowerCase().replaceAll("_", " ");
  return normalized.split(" ").map(w => w.charAt(0).toUpperCase() + w.slice(1)).join(" ");
}

// Detect Organic vs Chemical based on product info
function detectSubcategory(name, description, subcategory) {
  const source = `${name || ""} ${description || ""} ${subcategory || ""}`.toLowerCase();
  if (source.includes("organic") || source.includes("natural") || source.includes("bio")) {
    return "Organic";
  }
  if (
    source.includes("chemical") ||
    source.includes("urea") ||
    source.includes("dap") ||
    source.includes("potash") ||
    source.includes("npk") ||
    source.includes("granule")
  ) {
    return "Chemical";
  }
  return "Other";
}

function normalizeProducts(items) {
  if (!Array.isArray(items)) return [];

  return items
    .map((item) => {
      if (!item) return null;

      const rawId = item.product_id ?? item.id;
      const numericId = Number(rawId);
      if (!Number.isSafeInteger(numericId) || numericId <= 0) return null;
      const name = (item.name || item.product_name || "").trim() || `Product #${rawId}`;
      const description = (item.description || item.description_clean || "").trim() || `FarmFeed product #${rawId}`;
      const primaryCat = mapPrimaryCategory(item.category || item.primary_category);
      const subcat = detectSubcategory(name, description, item.subcategory);
      const offers = Array.isArray(item.offers)
        ? item.offers
            .map((offer) => ({
              vendorId: Number(offer.vendorId ?? offer.vendor_id),
              vendorName: String(offer.vendorName ?? offer.vendor_name ?? "Seller"),
              price: Number(offer.price ?? offer.vendorPrice ?? offer.vendor_price),
              stock: Number(offer.stock ?? offer.quantityInStock ?? offer.quantity_in_stock ?? 0)
            }))
            .filter((offer) => Number.isSafeInteger(offer.vendorId)
              && offer.vendorId > 0
              && Number.isFinite(offer.price)
              && offer.price > 0
              && Number.isInteger(offer.stock)
              && offer.stock >= 0)
            .sort((left, right) => left.price - right.price)
        : [];
      const selectedOffer = offers.find((offer) => offer.stock > 0) || offers[0] || null;

      return {
        id: numericId,
        name,
        description,
        price: selectedOffer?.price ?? 0,
        stock: selectedOffer?.stock ?? 0,
        image: item.imageUrl || item.image_url || item.image_link || item.image || "",
        primaryCategory: primaryCat,
        subcategory: subcat,
        rating: Number(item.rating ?? 0),
        totalReviews: Number(item.totalReviews ?? item.total_reviews ?? 0),
        offers,
        selectedOffer
      };
    })
    .filter(Boolean);
}

async function updateCartCount() {
  const badge = document.getElementById("cart-count");
  if (!badge) return;
  const farmerId = localStorage.getItem("farmer_id");
  const userType = localStorage.getItem("user_type");
  if (!farmerId || userType !== "farmer") {
    badge.textContent = "0";
    return;
  }
  try {
    const res = await fetch(`${API_BASE_URL}/api/cart/farmer/${farmerId}/count`);
    const data = await res.json();
    if (res.ok && data.success) {
      badge.textContent = String(data.itemCount || 0);
    }
  } catch (err) {
    console.warn("Failed to fetch cart count:", err);
  }
}

async function addToCart(product, quantity = 1, offer = product.selectedOffer) {
  const farmerId = localStorage.getItem("farmer_id");
  const userType = localStorage.getItem("user_type");

  if (!farmerId || userType !== "farmer") {
    if (globalThis.Toast) {
      Toast.warning("Please login as a farmer to add products to cart.");
    } else {
      alert("Please login as a farmer to add products to cart.");
    }
    setTimeout(() => {
      window.location.href = "Login.html";
    }, 1200);
    return;
  }
  if (!offer || !Number.isSafeInteger(offer.vendorId) || offer.stock < quantity) {
    if (globalThis.Toast) Toast.error("This seller does not have enough stock.");
    else alert("This seller does not have enough stock.");
    return;
  }

  try {
    const response = await fetch(`${API_BASE_URL}/api/cart/add`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        farmerId: Number(farmerId),
        productId: Number(product.id),
        vendorId: Number(offer.vendorId),
        quantity: Number(quantity)
      })
    });
    const data = await response.json();
    if (response.ok && data.success) {
      await updateCartCount();
      if (globalThis.Toast) {
        Toast.success(`${product.name} added to cart!`);
      } else {
        alert(`${product.name} added to cart!`);
      }
    } else {
      const msg = data.error || "Could not add product to cart";
      if (globalThis.Toast) {
        Toast.error(msg);
      } else {
        alert(msg);
      }
    }
  } catch (err) {
    console.error("Add to cart error:", err);
    if (globalThis.Toast) {
      Toast.error("Server error while adding to cart");
    } else {
      alert("Server error while adding to cart");
    }
  }
}

function saveCache(products) {
  try {
    const payload = {
      timestamp: Date.now(),
      products
    };
    sessionStorage.setItem(CACHE_KEY, JSON.stringify(payload));
  } catch (error) {
    console.warn("Unable to save product cache:", error);
  }
}

function readCache() {
  try {
    const raw = sessionStorage.getItem(CACHE_KEY);
    if (!raw) return null;

    const parsed = JSON.parse(raw);
    if (!parsed || !Array.isArray(parsed.products) || !parsed.timestamp) return null;

    if (Date.now() - parsed.timestamp > CACHE_TTL_MS) return null;

    return parsed.products;
  } catch (error) {
    console.warn("Unable to read product cache:", error);
    return null;
  }
}

function ProductCard({ product, onOpen }) {
  const handleAdd = (e) => {
    e.stopPropagation();
    addToCart(product);
  };

  return e(
    "article",
    {
      className: "product-card",
      onClick: onOpen,
      onKeyDown: (event) => {
        if (event.target !== event.currentTarget) return;
        if (event.key === "Enter" || event.key === " ") {
          event.preventDefault();
          onOpen();
        }
      },
      tabIndex: 0,
      "aria-label": `View details for ${product.name}`
    },
    // Image
    e(
      "div",
      { className: "product-card-image" },
      product.image
        ? e("img", { src: product.image, alt: product.name, loading: "lazy" })
        : e("span", { className: "text-muted small" }, "No product image")
    ),
    // Body
    e(
      "div",
      { className: "product-card-body" },
      // Category badges
      e(
        "div",
        { className: "product-card-badges" },
        e("span", {
          className: "badge bg-primary",
        }, product.primaryCategory),
        e("span", {
          className: "badge bg-info",
        }, product.subcategory)
      ),
      // Title
      e("h6", {
        className: "product-card-title",
      }, product.name),
      // Rating
      e("div", {
        className: "product-card-rating",
      }, `⭐ ${product.rating}`),
      // Description
      e("p", {
        className: "product-card-description",
      }, product.description),
      // Price
      e("div", {
        className: "product-card-price",
      }, product.selectedOffer
        ? `₹${Number(product.price).toLocaleString("en-IN")}`
        : "No active offer"),
      // Stock
      e("div", {
        className: "product-card-stock",
      }, product.selectedOffer
        ? `Stock: ${product.stock} units · ${product.selectedOffer.vendorName}`
        : "No seller currently listed"),

      e(
        "button",
        {
          className: "btn btn-outline-success",
          onClick: (event) => {
            event.stopPropagation();
            onOpen();
          }
        },
        "View Details"
      ),
      e(
        "button",
        {
          className: "product-card-button",
          onClick: handleAdd,
          disabled: !product.selectedOffer || product.stock <= 0
        },
        product.selectedOffer && product.stock > 0 ? "Add to Cart" : "Unavailable"
      )
    )
  );
}

function HomeCatalogApp() {
  const [products, setProducts] = React.useState([]);
  const [activePrimaryCategory, setActivePrimaryCategory] = React.useState("All");
  const [searchQuery, setSearchQuery] = React.useState("");
  const [loading, setLoading] = React.useState(true);
  const [error, setError] = React.useState("");
  const [selectedProduct, setSelectedProduct] = React.useState(null);
  const [selectedOfferId, setSelectedOfferId] = React.useState("");
  const [isDetailOpen, setIsDetailOpen] = React.useState(false);

  // Get unique primary categories (All, Seed, Crop Production, Crop Nutrition, Other)
  const primaryCategories = React.useMemo(() => {
    const cats = new Set(products.map(p => p.primaryCategory).filter(p => p !== "Other"));
    const baseCategories = ["All", "Seed", "Crop Production", "Crop Nutrition"];
    const existingByName = baseCategories.filter(cat => {
      if (cat === "All") return true;
      return Array.from(cats).includes(cat);
    });
    // Add "Other" if there are products with unknown/other categories
    const hasOther = products.some(p => !baseCategories.slice(1).includes(p.primaryCategory));
    return hasOther ? [...existingByName, "Other"] : existingByName;
  }, [products]);

  React.useEffect(() => {
    if (!isDetailOpen) return undefined;
    const closeOnEscape = (event) => {
      if (event.key === "Escape") setIsDetailOpen(false);
    };
    document.addEventListener("keydown", closeOnEscape);
    return () => document.removeEventListener("keydown", closeOnEscape);
  }, [isDetailOpen]);

  React.useEffect(() => {
    updateCartCount();

    const cached = readCache();
    if (cached) {
      setProducts(normalizeProducts(cached));
      setLoading(false);
    }

    const searchBox = document.getElementById("searchBox");
    const onSearchInput = () => {
      setSearchQuery((searchBox ? searchBox.value : "").trim().toLowerCase());
    };

    if (searchBox) searchBox.addEventListener("input", onSearchInput);

    const controller = new AbortController();

    fetch(FERTILIZER_API, { signal: controller.signal })
      .then(async (response) => {
        if (!response.ok) {
          const text = await response.text().catch(() => null);
          console.error('Products fetch failed', response.status, text || response.statusText);
          throw new Error(`Failed with status ${response.status}: ${text || response.statusText}`);
        }
        return response.json();
      })
      .then((payload) => {
        const data = payload && (payload.data || payload) ? (payload.data || payload) : [];
        const normalized = normalizeProducts(data);
        if (normalized.length > 0) {
          setProducts(normalized);
          setError("");
          saveCache(data);
          return null;
        }

        // Try fallback if products empty
        return fetch(FERTILIZER_FALLBACK_API, { signal: controller.signal })
          .then(async (fallbackResponse) => {
            if (!fallbackResponse.ok) {
              const ftext = await fallbackResponse.text().catch(() => null);
              console.error('Fallback fetch failed', fallbackResponse.status, ftext || fallbackResponse.statusText);
              throw new Error(`Fallback failed with status ${fallbackResponse.status}: ${ftext || fallbackResponse.statusText}`);
            }
            return fallbackResponse.json();
          })
          .then((fallbackPayload) => {
            const fallbackData = fallbackPayload && (fallbackPayload.data || fallbackPayload) ? (fallbackPayload.data || fallbackPayload) : [];
            const fallbackNormalized = normalizeProducts(fallbackData);
            setProducts(fallbackNormalized);
            setError("");
            saveCache(fallbackData);
          });
      })
      .catch((fetchError) => {
        if (fetchError.name !== "AbortError") {
          console.error("Unable to load products:", fetchError);
          if (!cached) {
            setError("Could not load products from database. Please try again.");
          }
        }
      })
      .finally(() => setLoading(false));

    return () => {
      controller.abort();
      if (searchBox) searchBox.removeEventListener("input", onSearchInput);
    };
  }, []);

  const filteredProducts = React.useMemo(() => {
    return products.filter((product) => {
      // Handle "Other" category - products not in the main categories
      let primaryOk = false;
      if (activePrimaryCategory === "All") {
        primaryOk = true;
      } else if (activePrimaryCategory === "Other") {
        const knownCategories = ["Seed", "Crop Production", "Crop Nutrition"];
        primaryOk = !knownCategories.includes(product.primaryCategory);
      } else {
        primaryOk = product.primaryCategory === activePrimaryCategory;
      }

      if (!primaryOk) return false;

      if (!searchQuery) return true;

      const name = (product.name || "").toLowerCase();
      const description = (product.description || "").toLowerCase();
      return name.includes(searchQuery) || description.includes(searchQuery);
    });
  }, [products, activePrimaryCategory, searchQuery]);

  const content = [];

  if (loading) {
    content.push(
      e(
        "div",
        { className: "col-12 text-center py-5", key: "loading" },
        e("div", { className: "spinner-border text-success", role: "status" },
          e("span", { className: "visually-hidden" }, "Loading...")
        ),
        e("p", { className: "mt-2 text-muted" }, "Loading products...")
      )
    );
  }

  if (!loading && error) {
    content.push(
      e(
        "div",
        { className: "col-12 text-center py-5 text-danger", key: "error" },
        error
      )
    );
  }

  if (!loading && !error && filteredProducts.length === 0) {
    content.push(
      e(
        "div",
        { className: "col-12 text-center py-5 text-muted", key: "empty" },
        "No products found. Try another filter or search."
      )
    );
  }

  if (!loading && !error && filteredProducts.length > 0) {
    filteredProducts.forEach((product) => {
      content.push(
        e(
          "div",
          { 
            className: "col-12 col-sm-6 col-md-4 col-lg-3",
            key: `p-${product.id}`,
            style: { marginBottom: "24px" }
          },
          e(ProductCard, { 
            product,
            onOpen: () => {
                setSelectedProduct(product);
                setSelectedOfferId(String(product.selectedOffer?.vendorId ?? ""));
                setIsDetailOpen(true);
            }
          })
        )
      );
    });
  }

  const selectedOffer = selectedProduct?.offers.find(
    (offer) => String(offer.vendorId) === selectedOfferId
  ) || selectedProduct?.selectedOffer || null;

  const DetailModal = isDetailOpen && selectedProduct && e(
    "div",
    {
      className: "modal d-block",
      role: "dialog",
      "aria-modal": "true",
      "aria-labelledby": "product-detail-title",
      style: { 
        backgroundColor: "rgba(0,0,0,0.5)", 
        display: "flex", 
        justifyContent: "center", 
        alignItems: "center",
        position: "fixed",
        top: 0,
        left: 0,
        right: 0,
        bottom: 0,
        zIndex: 9999
      },
      onClick: () => setIsDetailOpen(false)
    },
    e(
      "div",
      {
        className: "modal-dialog modal-lg",
        style: { maxWidth: "600px", marginTop: "50px" },
        onClick: (event) => event.stopPropagation()
      },
      e(
        "div",
        { className: "modal-content" },
        e(
          "div",
          { className: "modal-header bg-success text-white" },
          e("h5", { className: "modal-title", id: "product-detail-title" }, selectedProduct.name),
          e(
            "button",
            { 
              type: "button", 
              className: "btn-close btn-close-white", 
              "aria-label": "Close product details",
              onClick: () => setIsDetailOpen(false)
            }
          )
        ),
        e(
          "div",
          { className: "modal-body" },
          e(
            "div",
            { className: "row" },
            e(
              "div",
              { className: "col-md-5 mb-3" },
              selectedProduct.image
                ? e("img", {
                    src: selectedProduct.image,
                    alt: selectedProduct.name,
                    className: "img-fluid rounded",
                    style: { width: "100%", height: "300px", objectFit: "cover" }
                  })
                : e("p", { className: "text-muted" }, "No product image available")
            ),
            e(
              "div",
              { className: "col-md-7" },
              e(
                "div",
                { className: "mb-3" },
                e("span", { className: "badge bg-primary me-2" }, selectedProduct.primaryCategory),
                e("span", { className: "badge bg-info" }, selectedProduct.subcategory)
              ),
              e(
                "div",
                { className: "mb-3" },
                e("h6", { className: "text-muted" }, `Rating: ${selectedProduct.rating} ⭐ (${selectedProduct.totalReviews} reviews)`)
              ),
              e(
                "div",
                { className: "mb-3" },
                e("h4", { className: "text-success" }, selectedOffer
                  ? `₹${Number(selectedOffer.price).toLocaleString("en-IN")}`
                  : "No active seller offer")
              ),
              selectedProduct.offers.length > 0 && e(
                "div",
                { className: "mb-3" },
                e("label", { className: "form-label", htmlFor: "product-seller-offer" }, "Seller"),
                e("select", {
                  id: "product-seller-offer",
                  className: "form-select",
                  value: selectedOffer ? String(selectedOffer.vendorId) : "",
                  onChange: (event) => setSelectedOfferId(event.target.value)
                }, selectedProduct.offers.map((offer) => e(
                  "option",
                  { key: `offer-${offer.vendorId}`, value: String(offer.vendorId) },
                  `${offer.vendorName} · ₹${offer.price.toLocaleString("en-IN")} · ${offer.stock} in stock`
                )))
              ),
              e(
                "div",
                { className: "mb-3" },
                e("p", { className: "text-muted small" }, selectedOffer
                  ? `Stock: ${selectedOffer.stock} units available`
                  : "No seller has listed this product")
              ),
              e(
                "div",
                { className: "mb-4" },
                e("h6", { className: "fw-bold mb-2" }, "Description:"),
                e("p", { className: "text-muted small" }, selectedProduct.description)
              )
            )
          )
        ),
        e(
          "div",
          { className: "modal-footer" },
          e(
            "button",
            { type: "button", className: "btn btn-secondary", onClick: () => setIsDetailOpen(false) },
            "Close"
          ),
          e(
            "button",
            {
              type: "button",
              className: "btn btn-success",
              disabled: !selectedOffer || selectedOffer.stock < 1,
              onClick: () => {
                addToCart(selectedProduct, 1, selectedOffer);
                setIsDetailOpen(false);
              }
            },
            "Add to Cart"
          )
        )
      )
    )
  );

  return e(
    "div",
    { 
      className: "container-fluid",
      style: { padding: "20px", backgroundColor: "#ffffff", minHeight: "100vh" }
    },
    DetailModal,

    // Primary category filter bar (below navbar)
    e(
      "div",
      { 
        className: "mb-4",
        style: {
          display: "flex",
          gap: "10px",
          flexWrap: "wrap",
          paddingBottom: "12px",
          borderBottom: "1px solid #e0e0e0"
        }
      },
      primaryCategories.map((cat) =>
        e(
          "button",
          {
            key: `cat-${cat}`,
            className: `btn btn-sm ${activePrimaryCategory === cat ? "btn-success" : "btn-outline-success"}`,
            style: {
              padding: "8px 16px",
              fontSize: "13px",
              fontWeight: "600",
              borderRadius: "20px"
            },
            onClick: () => {
              setActivePrimaryCategory(cat);
            }
          },
          cat
        )
      )
    ),

    // Product count
    e(
      "div",
      { 
        className: "mb-3 text-muted",
        style: { fontSize: "13px" }
      },
      `Showing ${filteredProducts.length} product(s) out of ${products.length}`
    ),

    // Products grid with proper spacing
    e("div", { 
      className: "row",
      style: {
        marginLeft: "-12px",
        marginRight: "-12px"
      }
    }, content)
  );
}

document.addEventListener("DOMContentLoaded", function () {
  updateCartCount();
  const rootElement = document.getElementById("home-react-root");
  if (!rootElement) return;

  const root = ReactDOM.createRoot(rootElement);
  root.render(e(HomeCatalogApp));
});
