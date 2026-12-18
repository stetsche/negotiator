-- What the API and the UI show for a State or an Event besides its name. The columns keep each
-- label, description and Progress Order with the Definition Version that declares it.

-- People see an Event as a button, so like a State it needs a label. The table is empty when this
-- runs, because only the seed that follows writes definition rows.
ALTER TABLE event
    ADD COLUMN label VARCHAR(255) NOT NULL;

ALTER TABLE event
    ADD COLUMN description TEXT;

ALTER TABLE state
    ADD COLUMN description TEXT;

-- How far a State sits along its Lifecycle, lowest first. Nullable, because a State has a place in
-- the graph without one, and nothing reads it for a Negotiation State.
ALTER TABLE state
    ADD COLUMN progress_order INTEGER;
