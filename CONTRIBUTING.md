# Contributing

Contributions are what make the open source community such an amazing place to learn, inspire, and create. Any contributions you make are **greatly appreciated**.

If you have a suggestion that would make this better, please open an issue with the tag "enhancement", fork the repo and create a pull request. You can also simply open an issue with the tag "enhancement".
Don't forget to give the project a star! Thanks again!

1. Open an issue with the tag "enhancement"
2. Fork the Project
3. Create your Feature Branch (`git checkout -b feature/AmazingFeature`)
4. Commit your Changes (`git commit -m 'Add some AmazingFeature'`)
5. Push to the Branch (`git push origin feature/AmazingFeature`)
6. Open a Pull Request

More about this in the [CODE_OF_CONDUCT](/CODE_OF_CONDUCT.md) file.

## Spec Kit features

Spec Kit's `.specify/feature.json` is local to each checkout and is not tracked. To work on an
existing feature in a fresh checkout, set `SPECIFY_FEATURE_DIRECTORY` to its directory under
`specs/` in the environment that launches your Spec Kit session. For example:

```sh
export SPECIFY_FEATURE_DIRECTORY=specs/002-minimal-agent-runtime
```

Run Spec Kit commands from the repository root. Generate the feature's task list with
`/speckit.tasks` before running `/speckit.implement`. If a checklist contains unchecked items,
the implementation command asks for confirmation before proceeding.
