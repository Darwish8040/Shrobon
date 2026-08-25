You are working inside an existing Android application codebase.

I want you to redesign and refine the existing app so that it feels intentionally designed by a strong product designer rather than AI-generated.

Use these installed Agent Skills throughout this task:

* `unslop-ui`
* `impeccable`
* `unslop-text`
* `no-ai-slop`

Treat the existing application as a real production product.

Do NOT replace the application with a generic redesign.
Do NOT rewrite working functionality simply for stylistic reasons.
Do NOT change frameworks unless absolutely necessary.
Do NOT convert XML to Compose or Compose to XML unless I explicitly request it.
Do NOT change navigation, business logic, APIs, database behavior, authentication, or other functional systems unless required to fix an actual UI bug.

Detect the existing Android stack yourself, including whether the UI uses:

* Jetpack Compose
* XML layouts
* Material 2
* Material 3
* custom components
* an existing design system

Preserve the existing architecture.

# PRIMARY OBJECTIVE

Remove recognizable AI-design and AI-writing patterns from the existing app while preserving its identity and functionality.

The finished application should feel:

* intentional
* restrained
* coherent
* professionally designed
* native to Android
* visually distinctive without being gimmicky
* easy to scan
* consistent
* concise

Do not make it look like a generic AI-generated SaaS interface transplanted into an Android app.

# PHASE 1: INSPECT THE EXISTING APP

Before modifying code, inspect the project thoroughly.

Identify:

1. UI framework and architecture.
2. Theme files and design tokens.
3. Typography system.
4. Color system.
5. spacing system.
6. corner radius conventions.
7. elevation/shadow usage.
8. navigation patterns.
9. reusable components.
10. icons.
11. screens and important user flows.
12. all significant user-facing text.
13. accessibility patterns.
14. dark/light theme handling if present.

Also identify whether design values are centralized or hard-coded throughout individual screens.

Do not modify anything yet.

# PHASE 2: UNSLOP-UI AUDIT

Use `unslop-ui` to audit the existing application.

Look specifically for recognizable AI-generated UI patterns, including but not limited to:

* excessive cards
* cards nested inside cards
* every piece of content living inside a container
* excessive rounded rectangles
* excessive pill-shaped controls
* unnecessarily large border radii
* excessive gradients
* purple/blue AI gradients
* decorative gradient text
* unnecessary glow
* glassmorphism without functional purpose
* excessive shadows/elevation
* excessive floating surfaces
* decorative visual noise
* generic dashboard layouts
* repetitive three-column/three-card structures adapted awkwardly to mobile
* enormous headings
* excessive empty space
* poor information density
* repeated section structures
* unnecessary eyebrow labels
* oversized hero-style areas inside an application
* unnecessary promotional sections
* excessive badges
* generic metric cards
* too many accent colors
* excessive icon decoration
* emoji used as interface icons
* inconsistent spacing
* arbitrary padding
* everything being centered
* weak hierarchy
* every component competing for attention
* excessive animation
* unnecessary hover-inspired web patterns implemented on Android
* components that look more like a generated web landing page than a native mobile application

Also identify newer AI-design clichés, not just stereotypical purple-gradient designs.

Do not assume minimalism automatically equals better design.

Do not replace one AI aesthetic with another.

# PHASE 3: IMPECCABLE DESIGN CRITIQUE

Use `impeccable` to critique the app as an experienced mobile product designer.

Evaluate:

* hierarchy
* typography
* layout
* spacing
* color
* density
* alignment
* affordances
* consistency
* accessibility
* interaction design
* visual rhythm
* information architecture
* component reuse
* Android-native conventions
* Material conventions where appropriate

Pay particular attention to whether the design has clear editorial decisions.

A good interface should make it obvious:

* what is primary
* what is secondary
* what is interactive
* what belongs together
* what can safely be ignored

Do not suggest visual decoration merely to make the application look more "premium."

# PHASE 4: TEXT AND LANGUAGE AUDIT

Use both `unslop-text` and `no-ai-slop` to inspect all significant user-facing text.

This includes:

* screen titles
* subtitles
* onboarding
* settings descriptions
* dialog text
* empty states
* error states
* buttons
* cards
* tooltips
* notifications
* confirmation messages
* explanatory text
* feature descriptions
* promotional copy

Remove AI-writing patterns such as:

* em dashes
* unnecessary introductions
* unnecessary conclusions
* "It's not X, it's Y" constructions
* "not just X, but Y"
* fake profundity
* dramatic fragments
* excessive adjectives
* excessive adverbs
* generic motivational language
* vague benefits
* corporate buzzwords
* repetitive wording
* overly enthusiastic wording
* unnecessary explanation
* explaining obvious UI behavior
* marketing copy where plain interface copy would work better
* excessive capitalization
* clever CTA wording where a direct action label is better

Never use the em dash character.

Prefer short, concrete interface language.

For example, prefer:

"Save"

over:

"Save Your Changes"

when the context already makes the action obvious.

Prefer:

"Delete account"

over:

"Proceed With Account Deletion"

Prefer:

"No downloads yet"

over:

"Your downloaded content will appear here once you begin exploring."

Do not make everything conversational.
Do not make everything robotic either.
Use natural, concise product language.

# PHASE 5: CREATE A PRIORITIZED REVAMP PLAN

Before changing code, provide a concise audit grouped into:

## P0: Obvious AI Slop

Things that immediately make the app look or sound generated.

## P1: Design-System Problems

Typography, colors, spacing, radii, component inconsistency, hierarchy.

## P2: Screen-Level Problems

Layout and information architecture issues on specific screens.

## P3: Copy Problems

AI-generated wording, excessive text, weak CTAs and unclear labels.

## P4: Polish

Small refinements that should happen only after the larger problems are fixed.

For every significant recommendation explain briefly:

* what is wrong
* why it feels AI-generated or poorly designed
* what should replace it

Do not edit files until this audit is complete.

# PHASE 6: IMPLEMENT THE REVAMP

After completing the audit, proceed with implementation.

Work incrementally.

Start with the underlying design system before manually tweaking dozens of individual screens.

Prioritize, where applicable:

1. typography
2. semantic colors
3. spacing scale
4. corner radius system
5. elevation system
6. component styling
7. iconography
8. screen layouts
9. user-facing text
10. animation and polish

Prefer centralized changes.

For Jetpack Compose, investigate and use the project's theme and reusable composables.

For XML Android projects, investigate themes, styles, dimensions, colors, typography resources and reusable views/components.

Avoid scattering arbitrary values throughout the codebase.

# DESIGN PRINCIPLES

Use these principles throughout the redesign.

## Restraint

Not every element needs:

* a card
* a border
* an icon
* a background
* a badge
* a shadow
* an animation

Use visual treatment only when it communicates hierarchy, grouping, state, or interaction.

## Hierarchy

Every screen should have an obvious primary purpose.

Reduce competition between elements.

Secondary information should visually behave like secondary information.

## Density

Do not automatically increase whitespace.

Android interfaces often benefit from useful information density.

Use enough whitespace for clarity without making screens feel like oversized landing pages.

## Components

Avoid creating a different component treatment for every screen.

Reuse a small, intentional component vocabulary.

## Cards

Cards must have a reason to exist.

Do not put every section inside a rounded rectangle.

Where simple spacing, dividers, or hierarchy would work better, use those instead.

## Typography

Use typography to create hierarchy before relying on boxes and decoration.

Avoid having too many text styles.

Avoid oversized display headings unless the screen genuinely warrants one.

## Color

Use accent colors intentionally.

Do not decorate large portions of the interface with accent colors merely to make the app look visually interesting.

Avoid generic AI purple/blue gradients unless they are already a meaningful part of the brand.

## Motion

Animation should communicate:

* navigation
* state
* causality
* hierarchy
* feedback

Do not add animation merely because it looks impressive.

## Native Android Design

Respect Android interaction conventions.

Do not make the app feel like a responsive website running inside a phone.

Use Material guidance intelligently rather than mechanically.

The goal is not "make everything Material."

The goal is a coherent Android product.

# PRESERVE PRODUCT IDENTITY

Do not erase the application's existing visual identity if it has useful elements.

Identify what already works and preserve it.

The objective is:

existing identity
+
better hierarchy
+
better typography
+
better layout
+
less visual noise
+
less AI-generated copy
+
greater consistency

not:

existing app
→ completely unrelated trendy redesign

# DO NOT FALL INTO "ANTI-SLOP SLOP"

Avoid replacing generic AI design with another fashionable template.

Do not automatically introduce:

* brutalism
* neo-brutalism
* Swiss design
* glassmorphism
* bento grids
* beige editorial layouts
* serif headings
* monochrome minimalism
* giant typography
* neon accents
* retro interfaces

unless the existing product context genuinely supports them.

Do not chase Dribbble aesthetics at the expense of usability.

# SCREEN-BY-SCREEN REVIEW

Review all significant screens.

For each screen ask:

1. What is the user's primary goal here?
2. Is that goal visually obvious?
3. Is anything unnecessary?
4. Is anything repeated?
5. Are too many elements styled as equally important?
6. Can typography replace containers?
7. Can spacing replace borders?
8. Can text be shortened?
9. Are controls obvious?
10. Does this look like a native application rather than generated UI?
11. Is the design consistent with the rest of the product?

# COPY RULE

Whenever editing text, preserve the meaning.

Do not invent features, claims, statistics, promises, functionality, or product capabilities.

If existing text contains a factual claim, retain the substance unless it is clearly redundant.

# CODE QUALITY

While implementing the redesign:

* preserve existing functionality
* preserve accessibility semantics
* preserve testability
* reuse existing components where sensible
* consolidate repeated styling
* avoid unnecessary dependencies
* do not introduce a new UI library simply to redesign existing components
* keep code maintainable
* remove obsolete styling only after verifying it is no longer used

Run available build, lint, formatting and relevant tests after changes.

Fix regressions introduced by the redesign.

# WORKING STYLE

Make cohesive changes in reviewable batches.

Do not modify the entire application blindly in one giant pass.

Use roughly this order:

PASS 1
Design tokens and foundations.

PASS 2
Core reusable components.

PASS 3
Highest-traffic / most important screens.

PASS 4
Remaining screens.

PASS 5
User-facing copy.

PASS 6
Consistency and anti-slop audit.

PASS 7
Final polish.

After each major pass, inspect whether the changes are actually improving the product rather than merely making it different.

# FINAL AUDIT

When implementation is complete, run `unslop-ui` again.

Then run `impeccable` as a final critique.

Then run `unslop-text` and `no-ai-slop` across the final user-facing copy.

Look specifically for anything that has drifted back toward:

* generic AI design
* excessive containers
* unnecessary decoration
* repetitive layouts
* excessive rounded cards
* generic typography
* AI marketing language
* verbosity
* em dashes
* redundant explanations

Fix remaining high-confidence problems.

# FINAL REPORT

At completion, give me:

1. Major design problems found.
2. Major language problems found.
3. Design-system changes made.
4. Screens significantly redesigned.
5. Text significantly rewritten.
6. Components consolidated or removed.
7. AI-slop patterns eliminated.
8. Anything deliberately preserved and why.
9. Any remaining issues you recommend reviewing manually.
10. Build/test/lint results.

Do not claim completion until the app builds successfully, unless an unrelated pre-existing build failure prevents verification.

Begin by inspecting the existing project and using the four installed skills.

Do not edit anything until you have completed the initial audit.
