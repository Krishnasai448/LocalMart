-- =============================================================================
-- LocalMart Database Schema & Security Policies (Supabase Free / PostgreSQL)
-- Run this entire script inside your Supabase project's SQL Editor.
-- Compatible with a fresh Supabase project (no paid extensions required).
-- =============================================================================

-- Enable useful standard free extensions
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- -----------------------------------------------------------------------------
-- Helper: auto-update updated_at column using database clock (never client)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.set_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- -----------------------------------------------------------------------------
-- Helper: Haversine great-circle distance in kilometers (no paid map APIs)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.haversine_km(
    lat1 DOUBLE PRECISION,
    lon1 DOUBLE PRECISION,
    lat2 DOUBLE PRECISION,
    lon2 DOUBLE PRECISION
)
RETURNS DOUBLE PRECISION AS $$
DECLARE
    r CONSTANT DOUBLE PRECISION := 6371.0;
    dlat DOUBLE PRECISION;
    dlon DOUBLE PRECISION;
    a DOUBLE PRECISION;
BEGIN
    IF lat1 IS NULL OR lon1 IS NULL OR lat2 IS NULL OR lon2 IS NULL THEN
        RETURN NULL;
    END IF;
    dlat := RADIANS(lat2 - lat1);
    dlon := RADIANS(lon2 - lon1);
    a := SIN(dlat / 2) * SIN(dlat / 2)
       + COS(RADIANS(lat1)) * COS(RADIANS(lat2))
       * SIN(dlon / 2) * SIN(dlon / 2);
    RETURN r * 2 * ATAN2(SQRT(a), SQRT(GREATEST(0.0, 1.0 - a)));
END;
$$ LANGUAGE plpgsql IMMUTABLE;

-- -----------------------------------------------------------------------------
-- 1. PROFILES
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    full_name TEXT NOT NULL DEFAULT 'Neighbor' CHECK (char_length(full_name) BETWEEN 1 AND 80),
    avatar_url TEXT,
    bio TEXT DEFAULT '' CHECK (char_length(bio) <= 400),
    city TEXT DEFAULT '' CHECK (char_length(city) <= 80),
    state TEXT DEFAULT '' CHECK (char_length(state) <= 80),
    locality TEXT DEFAULT '' CHECK (char_length(locality) <= 100),
    phone_number TEXT CHECK (phone_number IS NULL OR char_length(phone_number) <= 20),
    show_phone BOOLEAN NOT NULL DEFAULT FALSE,
    is_verified BOOLEAN NOT NULL DEFAULT FALSE,
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'admin')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TRIGGER trg_profiles_updated_at
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Prevent users from self-promoting to admin or self-verifying
CREATE OR REPLACE FUNCTION public.protect_profile_privileged_fields()
RETURNS TRIGGER AS $$
BEGIN
    IF auth.role() = 'authenticated' THEN
        IF NEW.role IS DISTINCT FROM OLD.role THEN
            RAISE EXCEPTION 'Cannot change account role';
        END IF;
        IF NEW.is_verified IS DISTINCT FROM OLD.is_verified THEN
            RAISE EXCEPTION 'Cannot change verification status';
        END IF;
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_profiles_protect_fields
    BEFORE UPDATE ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.protect_profile_privileged_fields();

-- Auto-create profile row when a new user registers via Supabase Auth
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER AS $$
BEGIN
    INSERT INTO public.profiles (id, full_name, city, state)
    VALUES (
        NEW.id,
        COALESCE(NULLIF(TRIM(NEW.raw_user_meta_data->>'full_name'), ''), 'Neighbor'),
        COALESCE(TRIM(NEW.raw_user_meta_data->>'city'), ''),
        COALESCE(TRIM(NEW.raw_user_meta_data->>'state'), '')
    )
    ON CONFLICT (id) DO NOTHING;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- -----------------------------------------------------------------------------
-- 2. CATEGORIES (with parent_id for subcategories)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL CHECK (char_length(name) BETWEEN 1 AND 60),
    slug TEXT NOT NULL UNIQUE CHECK (char_length(slug) BETWEEN 1 AND 80),
    icon_name TEXT NOT NULL DEFAULT 'category',
    parent_id UUID REFERENCES public.categories(id) ON DELETE CASCADE,
    sort_order INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_categories_parent_sort ON public.categories(parent_id, sort_order);

-- Seed 15 initial categories + common subcategories (idempotent)
INSERT INTO public.categories (name, slug, icon_name, sort_order) VALUES
    ('Mobiles', 'mobiles', 'smartphone', 1),
    ('Electronics', 'electronics', 'devices', 2),
    ('Computers and Laptops', 'computers-laptops', 'laptop', 3),
    ('Furniture', 'furniture', 'chair', 4),
    ('Home Appliances', 'home-appliances', 'kitchen', 5),
    ('Vehicles', 'vehicles', 'directions_car', 6),
    ('Bikes and Scooters', 'bikes-scooters', 'two_wheeler', 7),
    ('Fashion', 'fashion', 'checkroom', 8),
    ('Home and Kitchen', 'home-kitchen', 'home', 9),
    ('Sports and Fitness', 'sports-fitness', 'fitness_center', 10),
    ('Books', 'books', 'menu_book', 11),
    ('Baby Products', 'baby-products', 'child_friendly', 12),
    ('Musical Instruments', 'musical-instruments', 'music_note', 13),
    ('Tools and Equipment', 'tools-equipment', 'build', 14),
    ('Other', 'other', 'category', 15)
ON CONFLICT (slug) DO NOTHING;

-- Subcategories
DO $$
DECLARE
    v_mobiles UUID;
    v_electronics UUID;
    v_computers UUID;
    v_furniture UUID;
    v_vehicles UUID;
    v_bikes UUID;
    v_fashion UUID;
    v_books UUID;
BEGIN
    SELECT id INTO v_mobiles FROM public.categories WHERE slug = 'mobiles';
    SELECT id INTO v_electronics FROM public.categories WHERE slug = 'electronics';
    SELECT id INTO v_computers FROM public.categories WHERE slug = 'computers-laptops';
    SELECT id INTO v_furniture FROM public.categories WHERE slug = 'furniture';
    SELECT id INTO v_vehicles FROM public.categories WHERE slug = 'vehicles';
    SELECT id INTO v_bikes FROM public.categories WHERE slug = 'bikes-scooters';
    SELECT id INTO v_fashion FROM public.categories WHERE slug = 'fashion';
    SELECT id INTO v_books FROM public.categories WHERE slug = 'books';

    INSERT INTO public.categories (name, slug, icon_name, parent_id, sort_order) VALUES
        ('Smartphones', 'smartphones', 'smartphone', v_mobiles, 1),
        ('Tablets', 'tablets', 'tablet', v_mobiles, 2),
        ('Mobile Accessories', 'mobile-accessories', 'headphones', v_mobiles, 3),
        ('TV & Audio', 'tv-audio', 'tv', v_electronics, 1),
        ('Cameras', 'cameras', 'photo_camera', v_electronics, 2),
        ('Gaming', 'gaming', 'sports_esports', v_electronics, 3),
        ('Laptops', 'laptops', 'laptop', v_computers, 1),
        ('Desktops', 'desktops', 'desktop_windows', v_computers, 2),
        ('Monitors & Parts', 'monitors-parts', 'memory', v_computers, 3),
        ('Sofas & Chairs', 'sofas-chairs', 'weekend', v_furniture, 1),
        ('Beds & Wardrobes', 'beds-wardrobes', 'bed', v_furniture, 2),
        ('Tables & Desks', 'tables-desks', 'table_restaurant', v_furniture, 3),
        ('Cars', 'cars', 'directions_car', v_vehicles, 1),
        ('Commercial Vehicles', 'commercial-vehicles', 'local_shipping', v_vehicles, 2),
        ('Motorcycles', 'motorcycles', 'two_wheeler', v_bikes, 1),
        ('Scooters', 'scooters', 'electric_scooter', v_bikes, 2),
        ('Bicycles', 'bicycles', 'pedal_bike', v_bikes, 3),
        ('Men', 'fashion-men', 'checkroom', v_fashion, 1),
        ('Women', 'fashion-women', 'checkroom', v_fashion, 2),
        ('Kids', 'fashion-kids', 'checkroom', v_fashion, 3),
        ('Academic & Exams', 'books-academic', 'school', v_books, 1),
        ('Fiction & Non-Fiction', 'books-general', 'menu_book', v_books, 2)
    ON CONFLICT (slug) DO NOTHING;
END $$;

-- -----------------------------------------------------------------------------
-- 3. LISTINGS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.listings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    seller_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL CHECK (char_length(title) BETWEEN 3 AND 120),
    description TEXT NOT NULL CHECK (char_length(description) BETWEEN 5 AND 4000),
    category_id UUID NOT NULL REFERENCES public.categories(id),
    subcategory_id UUID REFERENCES public.categories(id),
    price NUMERIC(12, 2) NOT NULL CHECK (price >= 0 AND price <= 100000000),
    condition TEXT NOT NULL CHECK (condition IN ('new', 'like_new', 'good', 'fair', 'for_parts')),
    brand TEXT CHECK (brand IS NULL OR char_length(brand) <= 80),
    state TEXT NOT NULL CHECK (char_length(state) BETWEEN 1 AND 80),
    city TEXT NOT NULL CHECK (char_length(city) BETWEEN 1 AND 80),
    locality TEXT NOT NULL CHECK (char_length(locality) BETWEEN 1 AND 100),
    latitude DOUBLE PRECISION CHECK (latitude IS NULL OR (latitude BETWEEN -90 AND 90)),
    longitude DOUBLE PRECISION CHECK (longitude IS NULL OR (longitude BETWEEN -180 AND 180)),
    is_negotiable BOOLEAN NOT NULL DEFAULT FALSE,
    contact_preference TEXT NOT NULL DEFAULT 'chat_only' CHECK (contact_preference IN ('chat_only', 'chat_and_call')),
    status TEXT NOT NULL DEFAULT 'active' CHECK (status IN ('active', 'sold', 'draft')),
    views_count INT NOT NULL DEFAULT 0,
    is_featured BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_listings_status_created ON public.listings(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_listings_category_status ON public.listings(category_id, status);
CREATE INDEX IF NOT EXISTS idx_listings_seller_status ON public.listings(seller_id, status);
CREATE INDEX IF NOT EXISTS idx_listings_price ON public.listings(price);
CREATE INDEX IF NOT EXISTS idx_listings_city_state ON public.listings(lower(city), lower(state));
CREATE INDEX IF NOT EXISTS idx_listings_lat_lon ON public.listings(latitude, longitude) WHERE latitude IS NOT NULL AND longitude IS NOT NULL;

CREATE TRIGGER trg_listings_updated_at
    BEFORE UPDATE ON public.listings
    FOR EACH ROW EXECUTE FUNCTION public.set_updated_at();

-- Basic anti-spam: prevent exceeding 25 active listings per account in 24h
CREATE OR REPLACE FUNCTION public.check_listing_rate_limit()
RETURNS TRIGGER AS $$
DECLARE
    recent_count INT;
BEGIN
    SELECT COUNT(*) INTO recent_count
    FROM public.listings
    WHERE seller_id = NEW.seller_id
      AND created_at > NOW() - INTERVAL '24 hours';
    IF recent_count >= 25 THEN
        RAISE EXCEPTION 'Daily posting limit reached (25 listings/day). Please try again later.';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_listings_rate_limit
    BEFORE INSERT ON public.listings
    FOR EACH ROW EXECUTE FUNCTION public.check_listing_rate_limit();

-- -----------------------------------------------------------------------------
-- 4. LISTING IMAGES (max 8 per listing)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.listing_images (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id UUID NOT NULL REFERENCES public.listings(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL CHECK (image_url ~ '^https://'),
    storage_path TEXT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0 CHECK (sort_order BETWEEN 0 AND 7),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_listing_images_listing_sort ON public.listing_images(listing_id, sort_order);

CREATE OR REPLACE FUNCTION public.enforce_max_listing_images()
RETURNS TRIGGER AS $$
DECLARE
    img_count INT;
BEGIN
    SELECT COUNT(*) INTO img_count
    FROM public.listing_images
    WHERE listing_id = NEW.listing_id;
    IF img_count >= 8 THEN
        RAISE EXCEPTION 'A maximum of 8 photos is allowed per listing.';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_enforce_max_listing_images
    BEFORE INSERT ON public.listing_images
    FOR EACH ROW EXECUTE FUNCTION public.enforce_max_listing_images();

-- -----------------------------------------------------------------------------
-- 5. FAVOURITES
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.favourites (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    listing_id UUID NOT NULL REFERENCES public.listings(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (user_id, listing_id)
);

CREATE INDEX IF NOT EXISTS idx_favourites_user ON public.favourites(user_id, created_at DESC);

-- -----------------------------------------------------------------------------
-- 6. CONVERSATIONS & 7. CONVERSATION PARTICIPANTS & 8. MESSAGES
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    listing_id UUID REFERENCES public.listings(id) ON DELETE SET NULL,
    buyer_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    seller_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    last_message_text TEXT DEFAULT '',
    last_message_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_different_users CHECK (buyer_id <> seller_id),
    UNIQUE (listing_id, buyer_id, seller_id)
);

CREATE INDEX IF NOT EXISTS idx_conversations_last_msg ON public.conversations(last_message_at DESC);

CREATE TABLE IF NOT EXISTS public.conversation_participants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    last_read_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    joined_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_conv_participants_user ON public.conversation_participants(user_id);

CREATE TABLE IF NOT EXISTS public.messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.conversations(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    body TEXT NOT NULL CHECK (char_length(TRIM(body)) BETWEEN 1 AND 2000),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_messages_conversation_created ON public.messages(conversation_id, created_at ASC);

-- -----------------------------------------------------------------------------
-- 9. REPORTS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.reports (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    reporter_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    listing_id UUID REFERENCES public.listings(id) ON DELETE SET NULL,
    conversation_id UUID REFERENCES public.conversations(id) ON DELETE SET NULL,
    reported_user_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    reason TEXT NOT NULL CHECK (char_length(TRIM(reason)) BETWEEN 3 AND 1000),
    status TEXT NOT NULL DEFAULT 'open' CHECK (status IN ('open', 'reviewing', 'resolved', 'dismissed')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

-- -----------------------------------------------------------------------------
-- 10. BLOCKED USERS
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.blocked_users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blocker_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    blocked_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_not_self_block CHECK (blocker_id <> blocked_id),
    UNIQUE (blocker_id, blocked_id)
);

-- -----------------------------------------------------------------------------
-- 11. NOTIFICATIONS (in-app + Realtime; no paid push provider required)
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    type TEXT NOT NULL CHECK (type IN ('new_message', 'new_enquiry', 'listing_status', 'account')),
    title TEXT NOT NULL CHECK (char_length(title) <= 120),
    body TEXT NOT NULL CHECK (char_length(body) <= 400),
    reference_id UUID,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_created ON public.notifications(user_id, created_at DESC);

-- Auto-update conversation preview + create notification when message is sent
CREATE OR REPLACE FUNCTION public.handle_new_message()
RETURNS TRIGGER AS $$
DECLARE
    v_recipient UUID;
    v_sender_name TEXT;
    v_listing_title TEXT;
BEGIN
    UPDATE public.conversations
    SET last_message_text = LEFT(NEW.body, 140),
        last_message_at = NEW.created_at
    WHERE id = NEW.conversation_id;

    SELECT full_name INTO v_sender_name FROM public.profiles WHERE id = NEW.sender_id;

    SELECT l.title INTO v_listing_title
    FROM public.conversations c
    LEFT JOIN public.listings l ON l.id = c.listing_id
    WHERE c.id = NEW.conversation_id;

    FOR v_recipient IN
        SELECT user_id FROM public.conversation_participants
        WHERE conversation_id = NEW.conversation_id AND user_id <> NEW.sender_id
    LOOP
        -- Skip notification if recipient has blocked sender
        IF NOT EXISTS (
            SELECT 1 FROM public.blocked_users
            WHERE blocker_id = v_recipient AND blocked_id = NEW.sender_id
        ) THEN
            INSERT INTO public.notifications (user_id, type, title, body, reference_id)
            VALUES (
                v_recipient,
                'new_message',
                COALESCE(v_sender_name, 'New message'),
                CASE WHEN v_listing_title IS NOT NULL
                     THEN v_listing_title || ': ' || LEFT(NEW.body, 120)
                     ELSE LEFT(NEW.body, 160)
                END,
                NEW.conversation_id
            );
        END IF;
    END LOOP;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

DROP TRIGGER IF EXISTS trg_on_new_message ON public.messages;
CREATE TRIGGER trg_on_new_message
    AFTER INSERT ON public.messages
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_message();

-- Notify seller when listing status changes
CREATE OR REPLACE FUNCTION public.handle_listing_status_change()
RETURNS TRIGGER AS $$
BEGIN
    IF OLD.status IS DISTINCT FROM NEW.status THEN
        INSERT INTO public.notifications (user_id, type, title, body, reference_id)
        VALUES (
            NEW.seller_id,
            'listing_status',
            'Listing updated',
            NEW.title || ' is now marked as ' || UPPER(NEW.status) || '.',
            NEW.id
        );
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

DROP TRIGGER IF EXISTS trg_listing_status_notify ON public.listings;
CREATE TRIGGER trg_listing_status_notify
    AFTER UPDATE OF status ON public.listings
    FOR EACH ROW EXECUTE FUNCTION public.handle_listing_status_change();

-- =============================================================================
-- RPC FUNCTIONS
-- =============================================================================

-- Safe helper checking admin status
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = auth.uid() AND role = 'admin'
    );
$$ LANGUAGE sql SECURITY DEFINER STABLE SET search_path = public;

-- Safe helper checking conversation membership
CREATE OR REPLACE FUNCTION public.is_conversation_participant(p_conversation_id UUID)
RETURNS BOOLEAN AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.conversation_participants
        WHERE conversation_id = p_conversation_id AND user_id = auth.uid()
    );
$$ LANGUAGE sql SECURITY DEFINER STABLE SET search_path = public;

-- Atomic get-or-create conversation (prevents duplicate threads)
CREATE OR REPLACE FUNCTION public.get_or_create_conversation(
    p_listing_id UUID,
    p_seller_id UUID
)
RETURNS UUID AS $$
DECLARE
    v_buyer_id UUID := auth.uid();
    v_conv_id UUID;
BEGIN
    IF v_buyer_id IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;
    IF v_buyer_id = p_seller_id THEN
        RAISE EXCEPTION 'You cannot message yourself';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.blocked_users
        WHERE (blocker_id = p_seller_id AND blocked_id = v_buyer_id)
    ) THEN
        RAISE EXCEPTION 'Unable to message this user';
    END IF;

    SELECT id INTO v_conv_id
    FROM public.conversations
    WHERE listing_id = p_listing_id AND buyer_id = v_buyer_id AND seller_id = p_seller_id
    LIMIT 1;

    IF v_conv_id IS NULL THEN
        INSERT INTO public.conversations (listing_id, buyer_id, seller_id)
        VALUES (p_listing_id, v_buyer_id, p_seller_id)
        RETURNING id INTO v_conv_id;

        INSERT INTO public.conversation_participants (conversation_id, user_id)
        VALUES (v_conv_id, v_buyer_id), (v_conv_id, p_seller_id)
        ON CONFLICT DO NOTHING;

        -- Send enquiry notification to seller
        INSERT INTO public.notifications (user_id, type, title, body, reference_id)
        VALUES (
            p_seller_id,
            'new_enquiry',
            'New buyer enquiry',
            'Someone started a conversation about your listing.',
            v_conv_id
        );
    END IF;

    RETURN v_conv_id;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public;

-- Server-side paginated search + filter + distance calculation
CREATE OR REPLACE FUNCTION public.search_listings(
    p_query TEXT DEFAULT NULL,
    p_category_id UUID DEFAULT NULL,
    p_subcategory_id UUID DEFAULT NULL,
    p_condition TEXT DEFAULT NULL,
    p_min_price NUMERIC DEFAULT NULL,
    p_max_price NUMERIC DEFAULT NULL,
    p_negotiable_only BOOLEAN DEFAULT FALSE,
    p_user_lat DOUBLE PRECISION DEFAULT NULL,
    p_user_lon DOUBLE PRECISION DEFAULT NULL,
    p_max_distance_km DOUBLE PRECISION DEFAULT NULL,
    p_city TEXT DEFAULT NULL,
    p_sort TEXT DEFAULT 'newest',
    p_limit INT DEFAULT 20,
    p_offset INT DEFAULT 0
)
RETURNS TABLE (
    id UUID,
    seller_id UUID,
    seller_name TEXT,
    seller_avatar TEXT,
    seller_verified BOOLEAN,
    title TEXT,
    description TEXT,
    category_id UUID,
    category_name TEXT,
    subcategory_id UUID,
    price NUMERIC,
    condition TEXT,
    brand TEXT,
    state TEXT,
    city TEXT,
    locality TEXT,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    distance_km DOUBLE PRECISION,
    is_negotiable BOOLEAN,
    contact_preference TEXT,
    status TEXT,
    is_featured BOOLEAN,
    cover_image_url TEXT,
    created_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ
) AS $$
BEGIN
    RETURN QUERY
    SELECT
        l.id,
        l.seller_id,
        p.full_name AS seller_name,
        p.avatar_url AS seller_avatar,
        p.is_verified AS seller_verified,
        l.title,
        l.description,
        l.category_id,
        c.name AS category_name,
        l.subcategory_id,
        l.price,
        l.condition,
        l.brand,
        l.state,
        l.city,
        l.locality,
        l.latitude,
        l.longitude,
        public.haversine_km(p_user_lat, p_user_lon, l.latitude, l.longitude) AS distance_km,
        l.is_negotiable,
        l.contact_preference,
        l.status,
        l.is_featured,
        (
            SELECT li.image_url
            FROM public.listing_images li
            WHERE li.listing_id = l.id
            ORDER BY li.sort_order ASC
            LIMIT 1
        ) AS cover_image_url,
        l.created_at,
        l.updated_at
    FROM public.listings l
    JOIN public.profiles p ON p.id = l.seller_id
    JOIN public.categories c ON c.id = l.category_id
    WHERE l.status = 'active'
      AND (p_category_id IS NULL OR l.category_id = p_category_id)
      AND (p_subcategory_id IS NULL OR l.subcategory_id = p_subcategory_id)
      AND (p_condition IS NULL OR l.condition = p_condition)
      AND (p_min_price IS NULL OR l.price >= p_min_price)
      AND (p_max_price IS NULL OR l.price <= p_max_price)
      AND (NOT COALESCE(p_negotiable_only, FALSE) OR l.is_negotiable = TRUE)
      AND (p_city IS NULL OR TRIM(p_city) = '' OR LOWER(l.city) LIKE '%' || LOWER(TRIM(p_city)) || '%')
      AND (
          p_query IS NULL OR TRIM(p_query) = '' OR
          l.title ILIKE '%' || TRIM(p_query) || '%' OR
          l.description ILIKE '%' || TRIM(p_query) || '%' OR
          COALESCE(l.brand, '') ILIKE '%' || TRIM(p_query) || '%' OR
          l.locality ILIKE '%' || TRIM(p_query) || '%' OR
          l.city ILIKE '%' || TRIM(p_query) || '%' OR
          c.name ILIKE '%' || TRIM(p_query) || '%'
      )
      AND (
          p_max_distance_km IS NULL OR p_user_lat IS NULL OR p_user_lon IS NULL OR
          (l.latitude IS NOT NULL AND l.longitude IS NOT NULL AND
           public.haversine_km(p_user_lat, p_user_lon, l.latitude, l.longitude) <= p_max_distance_km)
      )
    ORDER BY
        CASE WHEN p_sort = 'price_low' THEN l.price END ASC NULLS LAST,
        CASE WHEN p_sort = 'price_high' THEN l.price END DESC NULLS LAST,
        CASE WHEN p_sort = 'distance' THEN public.haversine_km(p_user_lat, p_user_lon, l.latitude, l.longitude) END ASC NULLS LAST,
        l.is_featured DESC,
        l.created_at DESC
    LIMIT LEAST(GREATEST(p_limit, 1), 50)
    OFFSET GREATEST(p_offset, 0);
END;
$$ LANGUAGE plpgsql STABLE SECURITY INVOKER;

-- Account deletion (user deletes ONLY their own account)
CREATE OR REPLACE FUNCTION public.delete_my_account()
RETURNS VOID AS $$
DECLARE
    v_uid UUID := auth.uid();
BEGIN
    IF v_uid IS NULL THEN
        RAISE EXCEPTION 'Authentication required';
    END IF;
    DELETE FROM auth.users WHERE id = v_uid;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = public, auth;

-- =============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- =============================================================================

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.categories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.listings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.listing_images ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.favourites ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversation_participants ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reports ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocked_users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

-- Profiles: public read (limited by client query — phone hidden unless show_phone=true)
CREATE POLICY profiles_select_public ON public.profiles
    FOR SELECT USING (TRUE);
CREATE POLICY profiles_insert_own ON public.profiles
    FOR INSERT WITH CHECK (auth.uid() = id);
CREATE POLICY profiles_update_own ON public.profiles
    FOR UPDATE USING (auth.uid() = id) WITH CHECK (auth.uid() = id);

-- Categories: public read, admin write
CREATE POLICY categories_select_public ON public.categories
    FOR SELECT USING (is_active = TRUE OR public.is_admin());
CREATE POLICY categories_admin_all ON public.categories
    FOR ALL USING (public.is_admin()) WITH CHECK (public.is_admin());

-- Listings: active listings readable publicly; owner sees drafts/sold; owner edits/deletes own only
CREATE POLICY listings_select ON public.listings
    FOR SELECT USING (status = 'active' OR seller_id = auth.uid() OR public.is_admin());
CREATE POLICY listings_insert_own ON public.listings
    FOR INSERT WITH CHECK (seller_id = auth.uid());
CREATE POLICY listings_update_own ON public.listings
    FOR UPDATE USING (seller_id = auth.uid() OR public.is_admin())
    WITH CHECK (seller_id = auth.uid() OR public.is_admin());
CREATE POLICY listings_delete_own ON public.listings
    FOR DELETE USING (seller_id = auth.uid() OR public.is_admin());

-- Listing Images: visible with listing; only listing owner can add/delete
CREATE POLICY listing_images_select ON public.listing_images
    FOR SELECT USING (
        EXISTS (
            SELECT 1 FROM public.listings l
            WHERE l.id = listing_id AND (l.status = 'active' OR l.seller_id = auth.uid() OR public.is_admin())
        )
    );
CREATE POLICY listing_images_insert_owner ON public.listing_images
    FOR INSERT WITH CHECK (
        EXISTS (SELECT 1 FROM public.listings l WHERE l.id = listing_id AND l.seller_id = auth.uid())
    );
CREATE POLICY listing_images_delete_owner ON public.listing_images
    FOR DELETE USING (
        EXISTS (SELECT 1 FROM public.listings l WHERE l.id = listing_id AND (l.seller_id = auth.uid() OR public.is_admin()))
    );

-- Favourites: strictly private to owner
CREATE POLICY favourites_own_all ON public.favourites
    FOR ALL USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Conversations: participants only
CREATE POLICY conversations_select_participant ON public.conversations
    FOR SELECT USING (buyer_id = auth.uid() OR seller_id = auth.uid());
CREATE POLICY conversations_insert_buyer ON public.conversations
    FOR INSERT WITH CHECK (buyer_id = auth.uid() AND buyer_id <> seller_id);

-- Conversation Participants: own or same conversation
CREATE POLICY conv_participants_select ON public.conversation_participants
    FOR SELECT USING (user_id = auth.uid() OR public.is_conversation_participant(conversation_id));
CREATE POLICY conv_participants_update_own ON public.conversation_participants
    FOR UPDATE USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());

-- Messages: strictly participants only; cannot spoof sender_id
CREATE POLICY messages_select_participant ON public.messages
    FOR SELECT USING (public.is_conversation_participant(conversation_id));
CREATE POLICY messages_insert_participant ON public.messages
    FOR INSERT WITH CHECK (
        sender_id = auth.uid() AND public.is_conversation_participant(conversation_id)
    );
CREATE POLICY messages_update_read ON public.messages
    FOR UPDATE USING (
        public.is_conversation_participant(conversation_id) AND sender_id <> auth.uid()
    )
    WITH CHECK (
        public.is_conversation_participant(conversation_id) AND sender_id <> auth.uid()
    );

-- Reports: user can submit & view own; admins view/manage all
CREATE POLICY reports_insert_own ON public.reports
    FOR INSERT WITH CHECK (reporter_id = auth.uid());
CREATE POLICY reports_select_own_or_admin ON public.reports
    FOR SELECT USING (reporter_id = auth.uid() OR public.is_admin());
CREATE POLICY reports_admin_update ON public.reports
    FOR UPDATE USING (public.is_admin()) WITH CHECK (public.is_admin());

-- Blocked Users: strictly private to blocker
CREATE POLICY blocked_users_own_all ON public.blocked_users
    FOR ALL USING (blocker_id = auth.uid()) WITH CHECK (blocker_id = auth.uid());

-- Notifications: strictly private to recipient
CREATE POLICY notifications_select_own ON public.notifications
    FOR SELECT USING (user_id = auth.uid());
CREATE POLICY notifications_update_own ON public.notifications
    FOR UPDATE USING (user_id = auth.uid()) WITH CHECK (user_id = auth.uid());
CREATE POLICY notifications_delete_own ON public.notifications
    FOR DELETE USING (user_id = auth.uid());

-- =============================================================================
-- STORAGE BUCKETS & POLICIES (public compressed images, owner-scoped uploads)
-- =============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES
    ('listing-images', 'listing-images', TRUE, 5242880, ARRAY['image/jpeg', 'image/webp', 'image/png']),
    ('avatars', 'avatars', TRUE, 2097152, ARRAY['image/jpeg', 'image/webp', 'image/png'])
ON CONFLICT (id) DO NOTHING;

-- Public read for marketplace images & avatars
CREATE POLICY storage_listing_images_read ON storage.objects
    FOR SELECT USING (bucket_id IN ('listing-images', 'avatars'));

-- Authenticated users can upload ONLY into their own <auth.uid()>/ folder
CREATE POLICY storage_listing_images_insert ON storage.objects
    FOR INSERT WITH CHECK (
        bucket_id IN ('listing-images', 'avatars')
        AND auth.role() = 'authenticated'
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_listing_images_update ON storage.objects
    FOR UPDATE USING (
        bucket_id IN ('listing-images', 'avatars')
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

CREATE POLICY storage_listing_images_delete ON storage.objects
    FOR DELETE USING (
        bucket_id IN ('listing-images', 'avatars')
        AND (storage.foldername(name))[1] = auth.uid()::TEXT
    );

-- =============================================================================
-- REALTIME PUBLICATION (for live chat & in-app notifications)
-- =============================================================================
DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.messages;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;

DO $$
BEGIN
    ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;
EXCEPTION WHEN duplicate_object THEN NULL;
END $$;
