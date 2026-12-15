# Mobile golem power

The mobile worker carries a removable spring battery and a separate engine fitting. The dock remains its home and its through-drive stays installed while the worker is away. An attached workshop supplies local orders. A remote assignment reserves stored power for travel and the return. See [Mobile golems](mobile-golems.md) for the released controls, costs and recovery rules.

Rear docking leaves the front clear for departure. A workstation behind the frame can supply work through that rear connection. A powered refinery can also drive the rear shaft coupling. The dock's top and bottom keep their vertical mechanical connection while its worker travels.

Spring cells store drive units. The first three sizes hold 24,000, 96,000 and 384,000 units by default. Their compression recipes retain the original components and accumulated charge. Thermal stores continue to hold joules. An engine that converts a hearth's heat into shaft work needs an explicit conversion and its own limits.

The first engine fitting accepts the existing sealed Advanced and Industrial Water Mills. These are real component stacks, so removal preserves their settings and identity. Their four tiers replenish 8, 16, 24 and 32 drive units per tick. The engine replenishes the battery within that limit, including during travel. It does not supply external rotational capacity.

The next engine candidate is a hearth with a Glowstone Crucible Core, kiln and heat exchanger. It needs an explicit thermal-to-drive conversion, operating limits and component-preserving installation. A battery-equipped service golem can later become a charger for its team.

An internal refinery is a later workstation module. It would inherit the complete refinery, its storage, meshes, engine controls and upgrades through the existing lossless integration rules. That worker could serve as a control or routing golem while smaller workers carry out remote tasks. Its larger responsibilities need visible orders, reservations and service capacity.

Workstation activity events provide the first connection between those roles. Readiness, material requests, assignments, paid starts and delivered results already identify the worker and its workstation. Docked manufacturing retains that interface. Mobile trips currently use the dock's saved cargo and revocable trip identity; later team dispatch can observe both interfaces. Events describe a live transition. Saved assignments and paid inventory provide recovery.
