if __name__ == "__main__":
    import uvicorn
    from truststore import inject_into_ssl

    inject_into_ssl()  # ensure system CA bundle is available for TLS verification

    uvicorn.run("muchabo.app:app", host="0.0.0.0", port=8080, reload=False, access_log=False)
